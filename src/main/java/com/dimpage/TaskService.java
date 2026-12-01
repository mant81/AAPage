package com.dimpage;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class TaskService {
    private final PageService pages;
    private final PageMapper mapper;
    private final ReminderEngine reminders;
    private final ObjectMapper json=new ObjectMapper();
    public TaskService(PageService pages,PageMapper mapper,ReminderEngine reminders){this.pages=pages;this.mapper=mapper;this.reminders=reminders;}
    @SuppressWarnings("unchecked") private Map<String,Object> parse(Object value){return json.readValue(value.toString(),Map.class);}
    private Map<String,Object> load(String owner) {
        pages.allPages(owner);
        var row=mapper.lockWorkspace(owner);var meta=parse(row.get("payload"));
        if(!Integer.valueOf(2).equals(meta.get("taskProtocol"))) {
            for(var task:TaskLinks.tasks(meta))initialize(owner,task);
            if(meta.get("trash") instanceof List<?> trash)for(Object raw:trash)
                if(raw instanceof Map<?,?> group && group.get("tasks") instanceof List<?> tasks)
                    for(Object item:tasks){@SuppressWarnings("unchecked") var task=(Map<String,Object>)item;initialize(owner,task);}
            var identifiers=new HashSet<Object>();
            for(var task:TaskLinks.tasks(meta))if(!identifiers.add(task.get("id")))fail(409,"중복된 기존 업무 ID를 확인하세요. 원본은 보존했습니다.");
            if(meta.get("trash") instanceof List<?> groups)for(Object raw:groups)
                if(raw instanceof Map<?,?> group && group.get("tasks") instanceof List<?> entries)
                    for(Object entry:entries)if(entry instanceof Map<?,?> task && !identifiers.add(task.get("id")))fail(409,"중복된 기존 업무 ID를 확인하세요. 원본은 보존했습니다.");
            meta.put("taskProtocol",2);write(owner,meta);
        }
        return meta;
    }
    private void initialize(String owner,Map<String,Object> task) {
        PageContent.id(task.get("id"));
        var page=mapper.page(owner,PageContent.id(task.get("page")));
        if(page==null)fail(409,"기존 업무의 페이지 참조를 확인하세요. 원본은 보존했습니다.");
        task.put("revision",1);task.putIfAbsent("title","기존 업무");task.putIfAbsent("description","");task.putIfAbsent("checklist",List.of());
        task.putIfAbsent("status","예정");task.putIfAbsent("priority","보통");task.putIfAbsent("due","");task.putIfAbsent("sourceItem",null);task.putIfAbsent("completedAt",null);
    }
    private void write(String owner,Map<String,Object> meta) {
        var row=mapper.lockWorkspace(owner);
        String payload=json.writeValueAsString(meta);if(payload.length()>2_000_000)fail(413,"업무 저장 한도를 초과했습니다.");
        mapper.writeMetadata(owner,((Number)row.get("revision")).longValue(),payload);reminders.reconcile(owner,meta);
    }
    private Map<String,Object> find(Map<String,Object> meta,String id) {
        return TaskLinks.tasks(meta).stream().filter(t->id.equals(t.get("id"))).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"업무를 찾을 수 없습니다."));
    }
    private Map<String,Object> page(String owner,String id) {
        var row=mapper.page(owner,PageContent.id(id));
        if(row==null||row.get("group")!=null)fail(404,"페이지를 찾을 수 없습니다.");
        var value=parse(row.get("json"));value.put("revision",row.get("revision"));return value;
    }
    public List<Map<String,Object>> list(String owner){return TaskLinks.tasks(load(owner));}
    public Map<String,Object> read(String owner,String id){return find(load(owner),PageContent.id(id));}
    private String text(Object value,int max,boolean required) {
        if(!(value instanceof String s)||s.length()>max||(required&&s.isBlank()))PageContent.bad();return ((String)value).strip();
    }
    @SuppressWarnings("unchecked")
    private void fields(Map<String,Object> task,Map<String,Object> body) {
        for(String key:body.keySet())if(!Set.of("id","revision","page","title","description","status","priority","due","checklist","sourceItem","remindMinutes","timezone","reminderTime").contains(key))PageContent.bad();
        for(String key:List.of("title","description","status","priority","due"))if(body.containsKey(key))task.put(key,text(body.get(key),key.equals("description")?10000:200,key.equals("title")));
        if(!Set.of("예정","진행 중","보류","완료").contains(task.get("status"))||!Set.of("낮음","보통","높음").contains(task.get("priority")))PageContent.bad();
        try{if(!Objects.toString(task.get("due"),"").isBlank())LocalDate.parse(task.get("due").toString());}catch(RuntimeException e){PageContent.bad();}
        if(body.containsKey("remindMinutes"))task.put("remindMinutes",CalendarRules.number(body.get("remindMinutes"),-1,10080));
        if(body.containsKey("timezone"))task.put("timezone",CalendarRules.zone(body.get("timezone")).getId());
        if(body.containsKey("reminderTime")){try{task.put("reminderTime",LocalTime.parse(CalendarRules.text(body.get("reminderTime"),8,true)).toString());}catch(DateTimeException exception){PageContent.bad();}}
        if(body.containsKey("checklist")) {
            if(!(body.get("checklist") instanceof List<?> values)||values.size()>1000)PageContent.bad();
            var items=new ArrayList<Map<String,Object>>();var ids=new HashSet<String>();
            for(Object raw:(List<?>)body.get("checklist")) {
                if(!(raw instanceof Map<?,?>))PageContent.bad();var item=(Map<String,Object>)raw;
                String id=PageContent.id(item.get("id"));if(!ids.add(id)||!(item.get("checked") instanceof Boolean))PageContent.bad();
                items.add(Map.of("id",id,"text",text(item.get("text"),2000,true),"checked",item.get("checked")));
            }
            task.put("checklist",items);
        }
    }
    public Map<String,Object> create(String owner,Map<String,Object> body) {
        var meta=load(owner);var source=page(owner,PageContent.id(body.get("page")));
        String itemId=body.get("sourceItem")==null?null:PageContent.id(body.get("sourceItem"));
        Map<String,Object> item=null;
        if(itemId!=null) {
            item=TaskLinks.items(source.get("content")).get(itemId);if(item==null)fail(404,"원본 체크 항목을 찾을 수 없습니다.");
            for(var existing:TaskLinks.tasks(meta))if(Objects.equals(existing.get("page"),body.get("page"))&&itemId.equals(existing.get("sourceItem")))return existing;
        }
        String id=body.containsKey("id")?PageContent.id(body.get("id")):UUID.randomUUID().toString();
        var task=new LinkedHashMap<String,Object>();task.put("id",id);task.put("page",body.get("page"));task.put("title","새 업무");task.put("description","");task.put("status","예정");task.put("priority","보통");task.put("due","");task.put("checklist",List.of());task.put("sourceItem",itemId);
        fields(task,body);
        if(item!=null){task.put("title",TaskLinks.title(item));task.put("status",TaskLinks.checked(item)?"완료":"예정");}
        for(var existing:TaskLinks.tasks(meta))if(id.equals(existing.get("id"))) {
            boolean identical=((Number)existing.get("revision")).longValue()==1;
            for(String key:task.keySet())identical&=Objects.equals(task.get(key),existing.get(key));
            if(identical)return existing;fail(409,"이미 사용한 업무 ID입니다.");
        }
        task.put("revision",1);task.put("createdAt",Instant.now().toString());task.put("updatedAt",task.get("createdAt"));task.put("completedAt","완료".equals(task.get("status"))?Instant.now().toString():null);
        TaskLinks.tasks(meta).add(task);write(owner,meta);return task;
    }
    public Map<String,Object> patch(String owner,String id,Map<String,Object> body) {
        var meta=load(owner);var task=find(meta,PageContent.id(id));long revision=((Number)task.get("revision")).longValue();
        if(PageContent.revision(body.get("revision"))!=revision)fail(409,"다른 창에서 업무가 변경되었습니다. 작성 내용을 보관하고 다시 불러오세요.");
        if(body.containsKey("sourceItem")||body.containsKey("id"))PageContent.bad();
        var previous=new LinkedHashMap<>(task);var source=page(owner,task.get("page").toString());
        if(task.get("sourceItem")!=null && ((body.containsKey("title")&&!Objects.equals(body.get("title"),task.get("title"))) || (body.containsKey("page")&&!Objects.equals(body.get("page"),task.get("page")))))fail(400,"연결된 제목·페이지는 원본 문서에서 변경하세요.");
        fields(task,body);
        if(body.containsKey("page")){page(owner,PageContent.id(body.get("page")));task.put("page",body.get("page"));}
        String status=task.get("status").toString();task.put("status",previous.get("status"));TaskLinks.completed(task,status);
        task.put("revision",revision+1);task.put("updatedAt",Instant.now().toString());
        if(Set.of("완료","보류").contains(status)||!Objects.equals(previous.get("due"),task.get("due")))TaskLinks.cancelNotifications(meta,id);
        write(owner,meta);
        if(task.get("sourceItem") instanceof String itemId) {
            var items=TaskLinks.items(source.get("content"));var item=items.get(itemId);
            if(item==null)fail(409,"원본 항목이 변경되었습니다. 문서를 다시 불러오세요.");
            boolean checked="완료".equals(status);
            if(TaskLinks.checked(item)!=checked) {
                TaskLinks.check(item,checked);
                pages.patch(owner,source.get("id").toString(),Map.of("revision",source.get("revision"),"content",source.get("content"),"body",markdownCheck(Objects.toString(source.get("body"),""),new ArrayList<>(items.keySet()).indexOf(itemId),checked)));
            }
        }
        return task;
    }
    private String markdownCheck(String body,int target,boolean checked) {
        String[] lines=body.split("\\n",-1);int index=0;boolean code=false;char fence=0;int fenceLength=0;
        for(int i=0;i<lines.length;i++) {
            String trim=lines[i].stripLeading().replaceFirst("^(>\\s*)+","");
            if(!trim.isEmpty() && (trim.charAt(0)=='`'||trim.charAt(0)=='~')) {
                char marker=trim.charAt(0);int length=0;while(length<trim.length()&&trim.charAt(length)==marker)length++;
                if(length>=3){if(!code){code=true;fence=marker;fenceLength=length;}else if(marker==fence&&length>=fenceLength&&trim.substring(length).isBlank())code=false;continue;}
            }
            if(!code && trim.matches("(?:[-*+]|[0-9]+[.)])\\s+\\[[ xX]\\].*")) {
                if(index++==target){lines[i]=lines[i].replaceFirst("\\[[ xX]\\]",checked?"[x]":"[ ]");break;}
            }
        }
        return String.join("\n",lines);
    }
    public void delete(String owner,String id,long expected) {
        var meta=load(owner);var task=find(meta,PageContent.id(id));
        if(((Number)task.get("revision")).longValue()!=expected)fail(409,"업무가 변경되었습니다. 다시 불러오세요.");
        TaskLinks.tasks(meta).remove(task);TaskLinks.cancelNotifications(meta,id);write(owner,meta);
    }
    public Map<String,Integer> importTasks(String owner,List<Map<String,Object>> incoming,String mode) {
        var meta=load(owner);var values=TaskLinks.tasks(meta);int created=0,replaced=0,skipped=0;
        for(var input:incoming) {
            String id=PageContent.id(input.get("id"));
            for(var group:ReminderEngine.list(meta.get("trash")))for(var deleted:ReminderEngine.list(group.get("tasks")))if(id.equals(deleted.get("id")))fail(409,"휴지통 업무 ID입니다. 사본 추가를 선택하세요.");
            var old=values.stream().filter(t->id.equals(t.get("id"))).findFirst().orElse(null);
            if(old!=null&&"skip".equals(mode)){skipped++;continue;}
            if(old!=null&&"copy".equals(mode))fail(409,"사본 업무 ID가 이미 있습니다.");
            var clean=new LinkedHashMap<String,Object>();clean.put("id",id);clean.put("page",PageContent.id(input.get("page")));
            clean.put("title","새 업무");clean.put("description","");clean.put("status","예정");clean.put("priority","보통");clean.put("due","");clean.put("checklist",List.of());
            var editable=new LinkedHashMap<String,Object>();
            for(String field:List.of("title","description","status","priority","due","checklist","remindMinutes","timezone","reminderTime"))if(input.containsKey(field))editable.put(field,input.get(field));
            fields(clean,editable);var source=page(owner,clean.get("page").toString());
            String sourceId=input.get("sourceItem")==null?null:PageContent.id(input.get("sourceItem"));
            clean.put("sourceItem",sourceId);
            if(sourceId!=null){var item=TaskLinks.items(source.get("content")).get(sourceId);if(item==null)fail(400,"복원 업무의 원본 체크 항목이 없습니다.");clean.put("title",TaskLinks.title(item));clean.put("status",TaskLinks.checked(item)?"완료":"예정");}
            clean.put("createdAt",importTime(input.get("createdAt")));clean.put("updatedAt",Instant.now().toString());
            clean.put("completedAt","완료".equals(clean.get("status"))?importTime(input.get("completedAt")):null);
            clean.put("revision",old==null?1L:((Number)old.get("revision")).longValue()+1);
            if(old==null){values.add(clean);created++;}else{values.set(values.indexOf(old),clean);replaced++;}
        }
        var sources=new HashSet<String>();for(var task:values)if(task.get("sourceItem")!=null&&!sources.add(task.get("page")+":"+task.get("sourceItem")))fail(409,"같은 체크 항목의 업무가 중복됩니다. 사본으로 추가하거나 기존 업무를 유지하세요.");
        write(owner,meta);return Map.of("created",created,"replaced",replaced,"skipped",skipped);
    }
    private Object importTime(Object value){if(value==null)return null;try{return Instant.parse(text(value,40,true)).toString();}catch(DateTimeException exception){PageContent.bad();return null;}}
    private void fail(int status,String message){throw new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
