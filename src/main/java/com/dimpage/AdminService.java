package com.dimpage;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminService {
    public record Grant(String owner,long roleRevision,long sessionVersion,long verifiedAt,long expiresAt) implements java.io.Serializable {}
    public record Confirmation(Grant grant,List<String> recoveryCodes) {}
    private record Actor(String owner,Map<String,Object> user,Map<String,Object> role) {}
    private record Attempt<T>(T value,int status,String error) {}
    private static final class Rejected extends RuntimeException {}
    private final AdminMapper mapper;private final PasswordEncoder passwords;private final AdminMfaCipher cipher;private final Clock clock;private final OperationMonitor monitor;private final Flyway flyway;private final TransactionTemplate tx;
    private final String mailMode;private final boolean remindersEnabled;private final BackupAutomation backups;private final org.springframework.beans.factory.ObjectProvider<RequestMetrics> requestMetrics;
    public AdminService(AdminMapper mapper,PasswordEncoder passwords,AdminMfaCipher cipher,Clock clock,OperationMonitor monitor,Flyway flyway,PlatformTransactionManager manager,@Value("${dimpage.mail.mode:file}") String mailMode,@Value("${dimpage.reminders.enabled:true}") boolean remindersEnabled,BackupAutomation backups,org.springframework.beans.factory.ObjectProvider<RequestMetrics> requestMetrics) {
        this.mapper=mapper;this.passwords=passwords;this.cipher=cipher;this.clock=clock;this.monitor=monitor;this.flyway=flyway;this.tx=new TransactionTemplate(manager);this.mailMode=mailMode;this.remindersEnabled=remindersEnabled;this.backups=backups;this.requestMetrics=requestMetrics;
    }
    private long number(Map<String,Object> value,String key){return ((Number)value.get(key)).longValue();}
    private boolean yes(Object value){return Boolean.TRUE.equals(value)||(value instanceof Number n&&n.intValue()==1);}
    private void fail(int code,String message){throw new ResponseStatusException(HttpStatus.valueOf(code),message);}
    private Actor actor(AccountPrincipal principal) {
        if(principal==null)fail(401,"로그인이 필요합니다.");
        var user=mapper.lockUser(principal.ownerId());
        if(user==null||!"ACTIVE".equals(user.get("status"))||user.get("verified")==null||number(user,"sessionVersion")!=principal.sessionVersion())fail(401,"로그인 상태를 다시 확인하세요.");
        var role=mapper.lockRole(principal.ownerId());
        if(role==null||!yes(role.get("enabled"))||!"OPERATOR".equals(role.get("role")))fail(403,"운영자 권한이 필요합니다.");
        return new Actor(principal.ownerId(),user,role);
    }
    private boolean valid(Actor actor,Grant grant) {
        return grant!=null&&grant.owner().equals(actor.owner)&&grant.roleRevision()==number(actor.role,"revision")&&grant.sessionVersion()==number(actor.user,"sessionVersion")&&grant.verifiedAt()<=clock.millis()&&grant.expiresAt()>clock.millis();
    }
    private void requireGrant(Actor actor,Grant grant){if(!valid(actor,grant))fail(403,"관리자 추가 인증이 필요합니다.");}
    private Grant grant(Actor actor){return new Grant(actor.owner,number(actor.role,"revision"),number(actor.user,"sessionVersion"),clock.millis(),clock.millis()+600_000);}
    private void audit(Actor actor,String target,String action,String outcome,String reason) {
        var value=new LinkedHashMap<String,Object>();value.put("id",UUID.randomUUID().toString());value.put("actor",actor.owner);value.put("target",target);value.put("action",action);value.put("outcome",outcome);value.put("reason",reason);value.put("time",clock.millis());mapper.audit(value);
    }
    private <T> T run(AccountPrincipal principal,Grant grant,boolean elevated,boolean authentication,Function<Actor,T> action) {
        Attempt<T> attempt=tx.execute(status->{
            var actor=actor(principal);if(elevated)requireGrant(actor,grant);
            if(authentication&&number(actor.role,"locked")>clock.millis())return new Attempt<T>(null,429,"관리자 추가 인증이 잠겼습니다. 제한 시간이 지난 뒤 다시 시도하세요.");
            try{return new Attempt<T>(action.apply(actor),0,null);}
            catch(Rejected rejected){
                int count=number(actor.role,"locked")>0&&number(actor.role,"locked")<=clock.millis()?1:((Number)actor.role.get("failures")).intValue()+1;
                long until=count>=5?clock.millis()+900_000:0;mapper.failure(actor.owner,count,until);audit(actor,null,"ADMIN_AUTH_REJECTED","FAILED","FACTOR_REJECTED");
                return new Attempt<T>(null,count>=5?429:403,"로그인 비밀번호와 사용하지 않은 현재 인증번호/복구 코드를 확인하세요.");
            }
        });
        if(attempt.status!=0)fail(attempt.status,attempt.error);return attempt.value;
    }
    private void password(Actor actor,Object value){if(!(value instanceof String text)||text.length()<12||text.length()>128||!passwords.matches(text,actor.user.get("passwordHash").toString()))throw new Rejected();}
    private String sessionBinding(String owner,String session){return TransferService.hash("DIMPage:admin:enroll:"+owner+":"+session);}
    private String recoveryHash(String owner,String value){return TransferService.hash("DIMPage:admin:recovery:"+owner+":"+value);}
    private List<String> newRecoveryCodes(Actor actor) {
        mapper.clearRecovery(actor.owner);var codes=new ArrayList<String>();
        for(int i=0;i<10;i++){String code=AdminTotp.recoveryCode();mapper.insertRecovery(actor.owner,recoveryHash(actor.owner,code));codes.add(code);}
        return codes;
    }
    private void factor(Actor actor,Map<String,Object> body,boolean allowRecovery) {
        if(actor.role.get("secret")==null)fail(403,"먼저 관리자 인증앱을 등록하세요.");
        Object code=body.get("code"),recovery=body.get("recovery");
        if(recovery instanceof String raw&&!raw.isBlank()) {
            if(!allowRecovery||(code instanceof String c&&!c.isBlank()))throw new Rejected();
            String normalized=raw.strip().replace("-","").toUpperCase(Locale.ROOT);
            if(!normalized.matches("[A-Z2-7]{26}")||mapper.consumeRecovery(actor.owner,recoveryHash(actor.owner,normalized),clock.millis())!=1)throw new Rejected();
            mapper.failure(actor.owner,0,0);audit(actor,null,"ADMIN_RECOVERY_USED","SUCCESS",null);return;
        }
        byte[] seed=cipher.decrypt(actor.owner,actor.role.get("secret").toString());
        try{long counter=AdminTotp.match(seed,code instanceof String s?s:null,clock.millis(),number(actor.role,"counter"));if(counter<0)throw new Rejected();mapper.counter(actor.owner,counter);}
        finally{Arrays.fill(seed,(byte)0);}
    }
    public Map<String,Object> authStatus(AccountPrincipal principal,Grant grant,String session) {
        return run(principal,grant,false,false,actor->{
            var result=new LinkedHashMap<String,Object>();result.put("enrolled",actor.role.get("secret")!=null);result.put("keyConfigured",cipher.available());result.put("verified",valid(actor,grant));
            result.put("expiresAt",valid(actor,grant)?grant.expiresAt():null);result.put("lockedUntil",number(actor.role,"locked"));result.put("recoveryRemaining",mapper.recoveryRemaining(actor.owner));
            result.put("pending",actor.role.get("pending")!=null&&actor.role.get("expires") instanceof Number until&&until.longValue()>clock.millis()&&sessionBinding(actor.owner,session).equals(actor.role.get("binding")));return result;
        });
    }
    public Map<String,Object> enroll(AccountPrincipal principal,Grant grant,String session,Object password) {
        return run(principal,grant,false,true,actor->{
            if(actor.role.get("secret")!=null)requireGrant(actor,grant);password(actor,password);
            byte[] seed=AdminTotp.newSeed();
            try{String encrypted=cipher.encrypt(actor.owner,seed),secret=AdminTotp.encode(seed);long expires=clock.millis()+300_000;
                mapper.pending(Map.of("owner",actor.owner,"cipher",encrypted,"binding",sessionBinding(actor.owner,session),"expires",expires));audit(actor,null,"ADMIN_ENROLL_STARTED","SUCCESS",null);
                String label=URLEncoder.encode("DIMPage:"+actor.user.get("email"),StandardCharsets.UTF_8);
                return Map.of("secret",secret,"uri","otpauth://totp/"+label+"?secret="+secret+"&issuer=DIMPage&algorithm=SHA1&digits=6&period=30","expiresAt",expires);
            }finally{Arrays.fill(seed,(byte)0);}
        });
    }
    public Confirmation confirm(AccountPrincipal principal,Grant grant,String session,Object code) {
        return run(principal,grant,false,true,actor->{
            if(actor.role.get("secret")!=null)requireGrant(actor,grant);
            if(actor.role.get("pending")==null||!(actor.role.get("expires") instanceof Number until)||until.longValue()<=clock.millis()||!sessionBinding(actor.owner,session).equals(actor.role.get("binding")))fail(403,"등록이 만료되었거나 다른 세션입니다. 다시 시작하세요.");
            byte[] seed=cipher.decrypt(actor.owner,actor.role.get("pending").toString());
            try{long counter=AdminTotp.match(seed,code instanceof String s?s:null,clock.millis(),-1);if(counter<0)throw new Rejected();
                mapper.activate(Map.of("owner",actor.owner,"cipher",actor.role.get("pending"),"counter",counter));actor.role.put("revision",number(actor.role,"revision")+1);
                var codes=newRecoveryCodes(actor);audit(actor,null,"ADMIN_MFA_CONFIRMED","SUCCESS",null);return new Confirmation(grant(actor),codes);
            }finally{Arrays.fill(seed,(byte)0);}
        });
    }
    public Grant verify(AccountPrincipal principal,Map<String,Object> body) {
        return run(principal,null,false,true,actor->{password(actor,body.get("password"));factor(actor,body,true);audit(actor,null,"ADMIN_STEP_UP","SUCCESS",null);return grant(actor);});
    }
    public Confirmation renewRecovery(AccountPrincipal principal,Grant grant,Map<String,Object> body) {
        return run(principal,grant,true,true,actor->{password(actor,body.get("password"));factor(actor,body,false);var codes=newRecoveryCodes(actor);mapper.rotateRecovery(actor.owner);actor.role.put("revision",number(actor.role,"revision")+1);audit(actor,null,"ADMIN_RECOVERY_RENEWED","SUCCESS",null);return new Confirmation(grant(actor),codes);});
    }
    public void lock(AccountPrincipal principal){run(principal,null,false,false,actor->{audit(actor,null,"ADMIN_STEP_DOWN","SUCCESS",null);return true;});}
    public Map<String,Object> overview(AccountPrincipal principal,Grant grant) {
        return run(principal,grant,true,false,actor->{
            var result=new LinkedHashMap<>(mapper.metrics(clock.millis()));var current=flyway.info().current();
            result.put("time",clock.millis());result.put("schemaVersion",current==null?null:current.getVersion().toString());result.put("mailMode",mailMode);result.put("remindersConfigured",remindersEnabled);result.put("worker",monitor.worker());result.put("backupStatus",backups.status().get("status"));result.put("backup",backups.status());
            var metrics=requestMetrics.getIfAvailable();result.put("requests",metrics==null?Map.of():metrics.snapshot());
            audit(actor,null,"ADMIN_OVERVIEW_READ","SUCCESS",null);return result;
        });
    }
    public Map<String,Object> statistics(AccountPrincipal principal,Grant grant) {
        return run(principal,grant,true,false,actor->{
            var days=new ArrayList<Map<String,Object>>();var today=clock.instant().atZone(java.time.ZoneOffset.UTC).toLocalDate();
            for(int offset=6;offset>=0;offset--){var day=today.minusDays(offset);var row=new LinkedHashMap<>(mapper.dayStats(java.sql.Timestamp.from(day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant()),java.sql.Timestamp.from(day.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant())));row.put("date",day.toString());days.add(row);}
            audit(actor,null,"ADMIN_STATISTICS_READ","SUCCESS",null);return Map.of("footprint",mapper.footprint(),"days",days,"time",clock.millis(),"timezone","UTC");
        });
    }
    public Map<String,Object> users(AccountPrincipal principal,Grant grant,String query,String status,String after) {
        if(query==null||query.length()>200||!Set.of("","ACTIVE","SUSPENDED","DELETED","DELETION_PENDING").contains(status)||after==null||after.length()>36)fail(400,"사용자 검색 조건을 확인하세요.");
        return run(principal,grant,true,false,actor->{String pattern=query.isBlank()?"":"%"+query.strip().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%";
            var rows=mapper.users(pattern,status,after);boolean more=rows.size()>25;var selected=rows.subList(0,Math.min(25,rows.size()));
            audit(actor,null,"ADMIN_USERS_READ","SUCCESS",null);return Map.of("items",selected,"next",more?selected.getLast().get("id"):"");
        });
    }
    public Map<String,Object> changeStatus(AccountPrincipal principal,Grant grant,String target,Map<String,Object> body) {
        return run(principal,grant,true,true,actor->{
            if(clock.millis()-grant.verifiedAt()>300_000)fail(403,"상태 변경 전 관리자 추가 인증을 다시 진행하세요.");
            password(actor,body.get("password"));String id=PageContent.id(target),status=Objects.toString(body.get("status"),""),reason=Objects.toString(body.get("reason"),"");
            if(!Set.of("ACTIVE","SUSPENDED").contains(status)||!Set.of("USER_REQUEST","ABUSE_REVIEW","SECURITY_INCIDENT","ACCOUNT_REVIEW").contains(reason)||!(body.get("revision") instanceof Number revision)||revision.longValue()<0||revision.longValue()!=revision.doubleValue())fail(400,"상태·사유·버전을 확인하세요.");
            if(actor.owner.equals(id)||mapper.role(id)!=null)fail(409,"운영자 계정은 별도 권한 절차에서 관리하세요.");
            var current=mapper.lockTarget(id);if(current==null)fail(404,"사용자를 찾을 수 없습니다.");
            if(mapper.lockRole(id)!=null)fail(409,"운영자 계정은 별도 권한 절차에서 관리하세요.");
            long expected=((Number)body.get("revision")).longValue();
            if(number(current,"revision")!=expected||!Set.of("ACTIVE","SUSPENDED").contains(current.get("status")))fail(409,"사용자 상태가 변경되었습니다. 최신 상태를 확인하세요.");
            if(status.equals(current.get("status")))return Map.of("id",id,"status",status,"revision",expected);
            if(mapper.changeStatus(id,expected,status)!=1)fail(409,"사용자 상태가 변경되었습니다.");
            audit(actor,id,status.equals("SUSPENDED")?"ADMIN_USER_SUSPENDED":"ADMIN_USER_REACTIVATED","SUCCESS",reason);return Map.of("id",id,"status",status,"revision",expected+1);
        });
    }
    public Map<String,Object> audits(AccountPrincipal principal,Grant grant,long before,String beforeId,String action) {
        if(before<0||beforeId==null||beforeId.length()>36||action==null||!action.matches("[A-Z_]{0,40}"))fail(400,"감사 조회 조건을 확인하세요.");
        return run(principal,grant,true,false,actor->{audit(actor,null,"ADMIN_AUDIT_READ","SUCCESS",null);var rows=mapper.audits(before,beforeId,action);boolean more=rows.size()>25;var selected=rows.subList(0,Math.min(25,rows.size()));var result=new LinkedHashMap<String,Object>();result.put("items",selected);result.put("next",more?Map.of("time",selected.getLast().get("time"),"id",selected.getLast().get("id")):null);return result;});
    }
}
