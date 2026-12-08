package com.dimpage;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TransferService {
    private final PageService pages;private final PageMapper pageMapper;private final TaskService tasks;private final CalendarService calendar;
    private final TransferMapper mapper;private final PasswordEncoder passwords;private final AuthMapper audit;private final Clock clock;private final TransactionTemplate tx;
    private final SecureRandom random=new SecureRandom();
    public TransferService(PageService pages,PageMapper pageMapper,TaskService tasks,CalendarService calendar,TransferMapper mapper,PasswordEncoder passwords,AuthMapper audit,Clock clock,PlatformTransactionManager transactions) {
        this.pages=pages;this.pageMapper=pageMapper;this.tasks=tasks;this.calendar=calendar;this.mapper=mapper;this.passwords=passwords;this.audit=audit;this.clock=clock;this.tx=new TransactionTemplate(transactions);
    }
    private String owner(Map<String,Object> user){return user.get("id").toString();}
    private void reauthenticate(Map<String,Object> user,Object password) {
        if(!(password instanceof String text)||text.length()<12||text.length()>128||!passwords.matches(text,user.get("passwordHash").toString()))fail(403,"로그인 비밀번호를 확인하세요.");
    }
    static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException exception){throw new IllegalStateException(exception);}}
    private Map<String,Object> receipt(String state,Map<String,Object> detail){var result=new LinkedHashMap<>(detail);result.put("state",state);return result;}
    private Map<String,Object> stage(String owner,String kind,String payload,String base,Map<String,Object> receipt) {
        byte[] bytes=new byte[32];random.nextBytes(bytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes),id=UUID.randomUUID().toString();
        var row=new LinkedHashMap<String,Object>();row.put("owner",owner);row.put("id",id);row.put("kind",kind);row.put("state",receipt.get("state"));row.put("hash",hash(token));row.put("created",clock.millis());row.put("expires",clock.millis()+300_000);row.put("base",base);row.put("payload",payload);row.put("receipt",TransferFormat.JSON.writeValueAsString(receipt));mapper.insert(row);
        var result=new LinkedHashMap<>(receipt);result.put("id",id);result.put("expiresAt",row.get("expires"));if("READY".equals(receipt.get("state")))result.put("token",token);return result;
    }
    @Transactional
    public Map<String,Object> export(Map<String,Object> user,Map<String,Object> body) {
        reauthenticate(user,body.get("password"));String owner=owner(user);calendar.initialize(owner);
        String format=Objects.toString(body.get("format"),"");if(!Set.of("json","bundle").contains(format))TransferFormat.bad("내보내기 형식을 선택하세요.");
        boolean vault=Boolean.TRUE.equals(body.get("includeVault"));if(vault&&!Boolean.TRUE.equals(body.get("consent")))TransferFormat.bad("보관함 백업에 별도로 동의하세요.");
        var source=TransferFormat.object(pages.snapshot(owner).get("data"));var data=new LinkedHashMap<String,Object>();
        for(String field:List.of("spaces","pages","tasks","events"))data.put(field,source.getOrDefault(field,List.of()));
        if(vault&&source.get("vault")!=null){VaultEnvelope.validate(source.get("vault"));data.put("vault",source.get("vault"));}
        var manifest=TransferFormat.manifest(data);TransferFormat.encode(manifest,"bundle".equals(format));
        var content=Map.of("format",format,"manifest",manifest);
        audit.audit(UUID.randomUUID().toString(),owner,"DATA_EXPORT_CREATED");
        return stage(owner,"EXPORT",TransferFormat.JSON.writeValueAsString(content),null,receipt("READY",Map.of("format",format,"includesVault",data.containsKey("vault"),"counts",counts(data))));
    }
    private Map<String,Integer> counts(Map<String,Object> data){var result=new LinkedHashMap<String,Integer>();for(String key:List.of("spaces","pages","tasks","events"))result.put(key,TransferFormat.list(data.get(key)).size());return result;}
    private Map<String,Object> authorized(String owner,String id,Object token,String kind) {
        var row=mapper.lock(owner,PageContent.id(id));if(row==null||!kind.equals(row.get("kind")))fail(404,"처리 요청을 찾을 수 없습니다.");
        if(!(token instanceof String value)||!value.matches("[A-Za-z0-9_-]{43}")||!MessageDigest.isEqual(hash(value).getBytes(StandardCharsets.US_ASCII),row.get("hash").toString().getBytes(StandardCharsets.US_ASCII)))fail(404,"처리 요청을 찾을 수 없습니다.");return row;
    }
    public record Download(byte[] bytes,String format){}
    @Transactional
    public Download download(String owner,String id,Object token) {
        var row=authorized(owner,id,token,"EXPORT");
        if(!"READY".equals(row.get("state"))||((Number)row.get("expires")).longValue()<=clock.millis())fail(410,"다운로드가 만료되었거나 이미 사용되었습니다.");
        var content=TransferFormat.object(TransferFormat.JSON.readValue(row.get("payload").toString(),Map.class));String format=content.get("format").toString();
        byte[] bytes=TransferFormat.encode(TransferFormat.object(content.get("manifest")),"bundle".equals(format));
        var receipt=TransferFormat.object(TransferFormat.JSON.readValue(row.get("receipt").toString(),Map.class));receipt.put("state","DOWNLOADED");mapper.finish(owner,id,"DOWNLOADED",TransferFormat.JSON.writeValueAsString(receipt));return new Download(bytes,format);
    }
    public Map<String,Object> inspect(String owner,byte[] bytes) {
        try{return TransferFormat.decode(bytes);}catch(ResponseStatusException exception){stage(owner,"IMPORT",null,null,receipt("FAILED",Map.of("phase","file","message",safe(exception))));throw exception;}
    }
    private String fingerprint(String owner) {
        var source=new LinkedHashMap<String,Object>();source.put("workspace",pageMapper.lockWorkspace(owner).get("revision"));
        for(String collection:List.of("spaces","pages")) {
            var values="spaces".equals(collection)?pageMapper.spaces(owner):pageMapper.pages(owner);var rows=new TreeMap<String,Object>();
            for(var row:values)rows.put(row.get("id").toString(),List.of(row.get("revision"),Objects.toString(row.get("group"),"")));
            source.put(collection,rows);
        }
        return hash(TransferFormat.JSON.writeValueAsString(source));
    }
    public Map<String,Object> preview(Map<String,Object> user,Map<String,Object> body) {
        reauthenticate(user,body.get("password"));String owner=owner(user);calendar.initialize(owner);
        String mode=Objects.toString(body.get("mode"),"");if(!Set.of("copy","skip","replace").contains(mode))TransferFormat.bad("충돌 처리 방법을 선택하세요.");
        String vaultPolicy=Objects.toString(body.getOrDefault("vaultPolicy","keep"));if(!Set.of("keep","replace").contains(vaultPolicy))TransferFormat.bad("보관함 처리 방법을 선택하세요.");
        try {
            if(TransferFormat.JSON.writeValueAsBytes(body.get("manifest")).length>TransferFormat.FILE_LIMIT)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"백업 크기 한도를 초과했습니다.");
            var manifest=TransferFormat.normalize(TransferFormat.object(body.get("manifest")));var source=TransferFormat.object(manifest.get("data"));
            if("replace".equals(vaultPolicy)&&(source.get("vault")==null||!Boolean.TRUE.equals(body.get("consent"))))TransferFormat.bad("보관함 교체에 별도 동의가 필요합니다.");
            var prepared=tx.execute(status->{
                String base=fingerprint(owner);var own=new HashSet<String>();for(var page:pageMapper.pages(owner))own.add(page.get("id").toString());
                var decisions=body.containsKey("decisions")?TransferFormat.object(body.get("decisions")):Map.<String,Object>of();
                var existing=new HashMap<String,Set<String>>();for(String collection:List.of("spaces","pages","tasks","events")){var ids=new HashSet<String>();if(Set.of("spaces","pages").contains(collection)){for(var item:collection.equals("spaces")?pageMapper.spaces(owner):pageMapper.pages(owner))if(item.get("group")==null)ids.add(item.get("id").toString());}else for(var item:ReminderEngine.list(TransferFormat.JSON.readValue(pageMapper.lockWorkspace(owner).get("payload").toString(),Map.class).get(collection)))ids.add(item.get("id").toString());existing.put(collection,ids);}
                var transformed=decisions.isEmpty()?TransferFormat.prepare(source,mode,own):TransferFormat.prepareMixed(source,mode,own,decisions,existing);var data=TransferFormat.object(transformed.get("data"));
                var current=TransferFormat.object(TransferFormat.JSON.readValue(pageMapper.lockWorkspace(owner).get("payload").toString(),Map.class));
                boolean keepRefs="replace".equals(vaultPolicy)||(source.get("vault")!=null&&Objects.equals(source.get("vault"),current.get("vault")));int removedRefs=0;
                if(!keepRefs)for(var page:TransferFormat.list(data.get("pages"))){Object refs=page.get("vaultRefs");if(refs instanceof List<?> values)removedRefs+=values.size();page.put("vaultRefs",List.of());}
                var content=new LinkedHashMap<String,Object>();content.put("data",data);content.put("mode",decisions.isEmpty()?mode:"replace");content.put("vaultPolicy",vaultPolicy);if(!decisions.isEmpty()){content.put("mixedSkipped",transformed.get("skipped"));content.put("decisionCount",transformed.get("decisionCount"));}
                var result=apply(owner,content);result.put("removedVaultRefs",removedRefs);result.put("removedLinks",transformed.get("removedLinks"));result.put("mode",mode);result.put("vaultPolicy",vaultPolicy);
                status.setRollbackOnly();return Map.<String,Object>of("base",base,"content",content,"result",result);
            });
            return stage(owner,"IMPORT",TransferFormat.JSON.writeValueAsString(prepared.get("content")),prepared.get("base").toString(),receipt("READY",TransferFormat.object(prepared.get("result"))));
        }catch(ResponseStatusException exception){return stage(owner,"IMPORT",null,null,receipt("FAILED",Map.of("phase","validation","message",safe(exception),"status",exception.getStatusCode().value())));}
    }
    private Map<String,Object> apply(String owner,Map<String,Object> content) {
        var data=TransferFormat.object(content.get("data"));String mode=content.get("mode").toString();var result=new LinkedHashMap<String,Object>();
        result.put("pagesAndSpaces",applying("스페이스/페이지 복원",()->pages.importGraph(owner,TransferFormat.list(data.get("spaces")),TransferFormat.list(data.get("pages")),mode)));
        result.put("tasks",applying("업무 복원",()->tasks.importTasks(owner,TransferFormat.list(data.get("tasks")),mode)));
        result.put("events",applying("일정 복원",()->calendar.importEvents(owner,TransferFormat.list(data.get("events")),mode)));
        if(content.get("mixedSkipped") instanceof Map<?,?> skipped){for(String key:List.of("pagesAndSpaces","tasks","events")){var counts=new LinkedHashMap<>(TransferFormat.object(result.get(key)));int extra="pagesAndSpaces".equals(key)?((Number)skipped.get("spaces")).intValue()+((Number)skipped.get("pages")).intValue():((Number)skipped.get(key)).intValue();counts.put("skipped",((Number)counts.get("skipped")).intValue()+extra);result.put(key,counts);}result.put("decisionCount",content.get("decisionCount"));}
        if("replace".equals(content.get("vaultPolicy"))) {
            VaultEnvelope.validate(data.get("vault"));long revision=((Number)pageMapper.lockWorkspace(owner).get("revision")).longValue();pages.saveMetadata(owner,revision,Map.of("vault",data.get("vault")));
        }
        return result;
    }
    private <T> T applying(String phase,java.util.function.Supplier<T> action){try{return action.get();}catch(ResponseStatusException exception){throw new ResponseStatusException(exception.getStatusCode(),phase+": "+safe(exception));}}
    public Map<String,Object> commit(String owner,String id,Object token) {
        try{return tx.execute(status->{
            calendar.initialize(owner);String base=fingerprint(owner);var row=authorized(owner,id,token,"IMPORT");
            if("APPLIED".equals(row.get("state")))return TransferFormat.object(TransferFormat.JSON.readValue(row.get("receipt").toString(),Map.class));
            if(!"READY".equals(row.get("state"))||((Number)row.get("expires")).longValue()<=clock.millis())fail(410,"복원 미리보기가 만료되었습니다. 다시 확인하세요.");
            if(!Objects.equals(base,row.get("base")))fail(409,"다른 변경이 감지되었습니다. 새 미리보기를 진행하세요.");
            var content=TransferFormat.object(TransferFormat.JSON.readValue(row.get("payload").toString(),Map.class));var result=apply(owner,content);
            var receipt=TransferFormat.object(TransferFormat.JSON.readValue(row.get("receipt").toString(),Map.class));receipt.putAll(result);receipt.put("state","APPLIED");receipt.put("id",id);receipt.put("appliedAt",clock.instant().toString());
            mapper.finish(owner,id,"APPLIED",TransferFormat.JSON.writeValueAsString(receipt));audit.audit(UUID.randomUUID().toString(),owner,"DATA_IMPORT_APPLIED");return receipt;
        });}catch(ResponseStatusException exception){
            if(exception.getStatusCode().value()==409)tx.executeWithoutResult(status->{var row=authorized(owner,id,token,"IMPORT");if("READY".equals(row.get("state")))mapper.finish(owner,id,"FAILED",TransferFormat.JSON.writeValueAsString(receipt("FAILED",Map.of("phase","commit","message",safe(exception)))));});
            throw exception;
        }
    }
    public List<Map<String,Object>> history(String owner){return mapper.history(owner).stream().map(row->{var value=new LinkedHashMap<>(row);value.put("receipt",TransferFormat.JSON.readValue(row.get("receipt").toString(),Map.class));return (Map<String,Object>)value;}).toList();}
    private String safe(ResponseStatusException exception){return exception.getReason()==null?"복원 입력을 확인하세요. 변경 사항은 적용하지 않았습니다.":exception.getReason();}
    private void fail(int status,String text){throw new ResponseStatusException(HttpStatus.valueOf(status),text);}
}
