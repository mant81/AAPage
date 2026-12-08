package com.dimpage;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

final class TransferFormat {
    static final int FILE_LIMIT=10*1024*1024, EXPANDED_LIMIT=20*1024*1024;
    static final ObjectMapper JSON=new ObjectMapper();
    private TransferFormat(){}
    static void bad(String text){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,text);}
    @SuppressWarnings("unchecked") static Map<String,Object> object(Object value){if(!(value instanceof Map<?,?>))bad("백업 객체 형식을 확인하세요.");return (Map<String,Object>)value;}
    @SuppressWarnings("unchecked") static List<Map<String,Object>> list(Object value){if(!(value instanceof List<?> values)||values.size()>1000)bad("목록은 최대 1,000개입니다.");for(Object item:(List<?>)value)object(item);return (List<Map<String,Object>>)value;}
    static Map<String,Object> cloneMap(Map<String,Object> value){return object(JSON.readValue(JSON.writeValueAsString(value),Map.class));}
    static Map<String,Object> manifest(Map<String,Object> data){return new LinkedHashMap<>(Map.of("format","DIMPage","version",1,"exportedAt",java.time.Instant.now().toString(),"data",data));}
    static Map<String,Object> normalize(Map<String,Object> raw) {
        Map<String,Object> data;
        if("DIMPage".equals(raw.get("format"))&&Integer.valueOf(1).equals(raw.get("version")))data=object(raw.get("data"));
        else if(raw.get("format")==null&&Integer.valueOf(1).equals(raw.get("schemaVersion")))data=raw;
        else {bad("지원하지 않는 백업 형식/버전입니다.");return null;}
        var clean=new LinkedHashMap<String,Object>();
        for(String collection:List.of("spaces","pages","tasks","events")) {
            var values=list(data.getOrDefault(collection,List.of()));var ids=new HashSet<String>();
            for(var item:values)if(!ids.add(PageContent.id(item.get("id"))))bad("백업 목록에 중복 ID가 있습니다.");
            clean.put(collection,values);
        }
        if(data.get("vault")!=null){VaultEnvelope.validate(data.get("vault"));clean.put("vault",data.get("vault"));}
        return manifest(clean);
    }
    static byte[] bounded(InputStream input,int limit) throws IOException {
        byte[] bytes=input.readNBytes(limit+1);if(bytes.length>limit)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"백업 크기 한도를 초과했습니다.");return bytes;
    }
    static Map<String,Object> decode(byte[] bytes) {
        if(bytes.length>FILE_LIMIT)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"파일은 10 MiB 이하로 선택하세요.");
        try {
            if(bytes.length>2&&bytes[0]=='P'&&bytes[1]=='K') {
                var entries=new LinkedHashMap<String,byte[]>();int total=0;
                try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes),StandardCharsets.UTF_8)) {
                    for(ZipEntry entry;(entry=zip.getNextEntry())!=null;) {
                        String name=entry.getName();
                        if(entries.size()>1000||entry.isDirectory()||!name.matches("manifest\\.json|pages/[A-Za-z0-9_-]{1,100}\\.md")||entries.containsKey(name))bad("허용되지 않거나 중복된 ZIP 항목입니다.");
                        byte[] value=bounded(zip,Math.min(FILE_LIMIT,EXPANDED_LIMIT-total));total+=value.length;entries.put(name,value);
                    }
                }
                if(!entries.containsKey("manifest.json"))bad("ZIP manifest.json이 없습니다.");
                var manifest=normalize(object(JSON.readValue(entries.remove("manifest.json"),Map.class)));
                for(var page:list(object(manifest.get("data")).get("pages"))) {
                    byte[] body=entries.remove("pages/"+PageContent.id(page.get("id"))+".md");
                    if(body==null||!Arrays.equals(body,Objects.toString(page.getOrDefault("body",""),"").getBytes(StandardCharsets.UTF_8)))bad("Markdown과 manifest의 페이지 내용이 다릅니다.");
                }
                if(!entries.isEmpty())bad("ZIP에 알 수 없는 페이지가 있습니다.");
                return manifest;
            }
            return normalize(object(JSON.readValue(bytes,Map.class)));
        } catch(ResponseStatusException exception){throw exception;}
        catch(Exception exception){bad("백업 파일을 읽을 수 없습니다. JSON/ZIP 형식을 확인하세요.");return null;}
    }
    static byte[] encode(Map<String,Object> manifest,boolean zipFormat) {
        byte[] raw=JSON.writeValueAsBytes(manifest);
        if(raw.length>FILE_LIMIT)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"내보내기 한도 10 MiB를 초과했습니다.");
        if(!zipFormat)return raw;
        try(var out=new ByteArrayOutputStream();var zip=new ZipOutputStream(out,StandardCharsets.UTF_8)) {
            zip.putNextEntry(new ZipEntry("manifest.json"));zip.write(raw);zip.closeEntry();
            for(var page:list(object(manifest.get("data")).get("pages"))) {
                zip.putNextEntry(new ZipEntry("pages/"+PageContent.id(page.get("id"))+".md"));
                zip.write(Objects.toString(page.getOrDefault("body",""),"").getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            }
            zip.finish();return out.toByteArray();
        }catch(IOException exception){throw new IllegalStateException("백업 묶음 생성 실패");}
    }
    static Map<String,Object> prepare(Map<String,Object> data,String mode,Set<String> ownPages) {
        var result=cloneMap(data);var maps=new HashMap<String,Map<String,String>>();
        for(String collection:List.of("spaces","pages","tasks","events")) {
            var ids=new HashMap<String,String>();for(var item:list(result.get(collection))){String id=PageContent.id(item.get("id"));ids.put(id,"copy".equals(mode)?UUID.randomUUID().toString():id);}maps.put(collection,ids);
        }
        var targets=new HashSet<>(ownPages);targets.addAll(maps.get("pages").values());int[] removed={0};
        for(String collection:List.of("spaces","pages","tasks","events"))for(var item:list(result.get(collection))) {
            item.put("id",maps.get(collection).get(item.get("id")));
            if("pages".equals(collection)) {
                item.put("space",mapped(maps.get("spaces"),item.get("space")));
                if(item.get("parent")!=null&&!"".equals(item.get("parent")))item.put("parent",mapped(maps.get("pages"),item.get("parent")));
                rewrite(item.get("content"),maps.get("pages"),targets,removed);
                if(item.get("body") instanceof String body)item.put("body",markdown(body,maps.get("pages"),targets));
            } else if(Set.of("tasks","events").contains(collection)) {
                item.put("page",mapped(maps.get("pages"),item.get("page")));
                if(item.get("exceptions") instanceof Map<?,?> exceptions)for(Object raw:exceptions.values())if(raw instanceof Map<?,?> exception&&!Boolean.TRUE.equals(exception.get("cancelled"))) {
                    var value=object(exception);value.put("page",mapped(maps.get("pages"),value.get("page")));
                }
            }
        }
        return Map.of("data",result,"removedLinks",removed[0]);
    }
    static Map<String,Object> prepareMixed(Map<String,Object> data,String mode,Set<String> ownPages,Map<String,Object> decisions,Map<String,Set<String>> existing){
        var collections=List.of("spaces","pages","tasks","events");if(decisions.keySet().stream().anyMatch(key->!collections.contains(key)))bad("알 수 없는 충돌 도메인입니다.");
        var result=cloneMap(data);var maps=new HashMap<String,Map<String,String>>();var policies=new HashMap<String,Map<String,String>>();var skipped=new LinkedHashMap<String,Integer>();int decisionCount=0;
        for(String collection:collections){
            var choices=decisions.containsKey(collection)?object(decisions.get(collection)):Map.<String,Object>of();if(choices.size()>1000)bad("충돌 정책 수를 확인하세요.");
            var ids=new HashMap<String,String>();var modes=new HashMap<String,String>();
            for(var item:list(result.get(collection))){String id=PageContent.id(item.get("id")),policy=Objects.toString(choices.getOrDefault(id,mode));if(!Set.of("copy","skip","replace").contains(policy))bad("충돌 처리 방법을 선택하세요.");ids.put(id,policy.equals("copy")?UUID.randomUUID().toString():id);modes.put(id,policy);}
            for(String id:choices.keySet())if(!ids.containsKey(id))bad("파일에 없는 충돌 항목입니다.");
            decisionCount+=choices.size();maps.put(collection,ids);policies.put(collection,modes);skipped.put(collection,0);
        }
        var targets=new HashSet<>(ownPages);targets.addAll(maps.get("pages").values());int[] removed={0};
        for(String collection:collections){var values=new ArrayList<Map<String,Object>>();for(var item:list(result.get(collection))){String original=item.get("id").toString();
            if("skip".equals(policies.get(collection).get(original))&&existing.getOrDefault(collection,Set.of()).contains(original)){skipped.put(collection,skipped.get(collection)+1);continue;}
            item.put("id",maps.get(collection).get(original));
            if(collection.equals("pages")){item.put("space",mapped(maps.get("spaces"),item.get("space")));if(item.get("parent")!=null&&!"".equals(item.get("parent")))item.put("parent",mapped(maps.get("pages"),item.get("parent")));rewrite(item.get("content"),maps.get("pages"),targets,removed);if(item.get("body") instanceof String body)item.put("body",markdown(body,maps.get("pages"),targets));}
            else if(Set.of("tasks","events").contains(collection)){item.put("page",mapped(maps.get("pages"),item.get("page")));if(item.get("exceptions") instanceof Map<?,?> exceptions)for(Object raw:exceptions.values())if(raw instanceof Map<?,?> value&&!Boolean.TRUE.equals(value.get("cancelled"))){var exception=object(value);exception.put("page",mapped(maps.get("pages"),exception.get("page")));}}
            values.add(item);
        }result.put(collection,values);}
        return Map.of("data",result,"removedLinks",removed[0],"skipped",skipped,"decisionCount",decisionCount);
    }
    private static Object mapped(Map<String,String> ids,Object value){return ids.getOrDefault(Objects.toString(value,""),Objects.toString(value,""));}
    private static void rewrite(Object value,Map<String,String> ids,Set<String> targets,int[] removed) {
        if(!(value instanceof Map<?,?>))return;var node=object(value);
        if(node.get("marks") instanceof List<?> marks) {
            var clean=new ArrayList<Object>();
            for(Object raw:marks){var mark=object(raw);boolean keep=true;
                if("link".equals(mark.get("type"))&&mark.get("attrs") instanceof Map<?,?>) {
                    var attrs=object(mark.get("attrs"));String href=Objects.toString(attrs.get("href"),"");
                    if(href.startsWith("/?page=")){String id=href.substring(7),newId=ids.getOrDefault(id,id);keep=targets.contains(newId);if(keep)attrs.put("href","/?page="+newId);else removed[0]++;}
                }
                if(keep)clean.add(mark);
            }
            node.put("marks",clean);
        }
        if(node.get("content") instanceof List<?> children)for(Object child:children)rewrite(child,ids,targets,removed);
    }
    private static String markdown(String body,Map<String,String> ids,Set<String> targets) {
        var output=new StringBuilder();boolean fenced=false;char fence=0;int fenceLength=0;boolean first=true;
        for(String line:body.split("\\n",-1)) {
            if(!first)output.append('\n');first=false;String trim=line.stripLeading();
            if(trim.matches("[`~]{3,}.*")){char marker=trim.charAt(0);int length=0;while(length<trim.length()&&trim.charAt(length)==marker)length++;
                if(length>=3&&(!fenced||(marker==fence&&length>=fenceLength&&trim.substring(length).isBlank()))){fenced=!fenced;fence=marker;fenceLength=length;output.append(line);continue;}}
            if(fenced){output.append(line);continue;}
            int inline=0;
            for(int i=0;i<line.length();) {
                char c=line.charAt(i);
                if(c=='\\'&&i+1<line.length()){output.append(line,i,i+2);i+=2;continue;}
                if(c=='`'){int end=i+1;while(end<line.length()&&line.charAt(end)=='`')end++;int run=end-i;if(inline==0)inline=run;else if(inline==run)inline=0;output.append(line,i,end);i=end;continue;}
                if(inline==0&&line.startsWith("](/?page=",i)){int end=line.indexOf(')',i+9);if(end>0){String id=line.substring(i+9,end),next=ids.getOrDefault(id,id);output.append(targets.contains(next)?"](/?page="+next+")":"]");i=end+1;continue;}}
                output.append(c);i++;
            }
        }
        return output.toString();
    }
}
