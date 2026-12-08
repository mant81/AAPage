package com.dimpage;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class CalendarService {
    private final PageService pages;private final TaskService tasks;private final PageMapper mapper;private final ReminderMapper reminders;private final ReminderEngine engine;private final Clock clock;
    private final ObjectMapper json=new ObjectMapper();
    public CalendarService(PageService pages,TaskService tasks,PageMapper mapper,ReminderMapper reminders,ReminderEngine engine,Clock clock){this.pages=pages;this.tasks=tasks;this.mapper=mapper;this.reminders=reminders;this.engine=engine;this.clock=clock;}
    private Map<String,Object> load(String owner) {
        tasks.list(owner);var row=mapper.lockWorkspace(owner);var meta=engine.parse(row.get("payload"));
        if(!Integer.valueOf(2).equals(meta.get("calendarProtocol"))) {
            var events=new ArrayList<Map<String,Object>>();var identifiers=new HashSet<String>();
            for(var legacy:ReminderEngine.list(meta.get("events")))events.add(legacy(owner,legacy,identifiers));
            var trash=new ArrayList<Map<String,Object>>();for(var old:ReminderEngine.list(meta.get("trash"))){var group=new LinkedHashMap<>(old);var deleted=new ArrayList<Map<String,Object>>();for(var event:ReminderEngine.list(old.get("events")))deleted.add(legacy(owner,event,identifiers));group.put("events",deleted);trash.add(group);}
            meta.put("events",events);meta.put("trash",trash);
            var notificationIds=new HashSet<String>();
            for(var old:ReminderEngine.list(meta.get("notifications"))) {
                String id=PageContent.id(old.get("id"));if(!notificationIds.add(id)||reminders.notification(owner,id)!=null)fail(409,"기존 알림 ID가 중복됩니다. 원본은 보존했습니다.");var note=new LinkedHashMap<>(old);note.putIfAbsent("title","알림");note.putIfAbsent("text","");
                long created=0;try{created=Instant.parse(Objects.toString(old.get("time"),"")).toEpochMilli();}catch(DateTimeException ignored){note.put("time",null);note.put("legacyTimeUnknown",true);}
                if(reminders.notification(owner,id)==null)engine.insertNotification(owner,note,null,created,Boolean.TRUE.equals(old.get("read"))?clock.millis():null);
            }
            meta.remove("notifications");meta.put("calendarProtocol",2);meta.put("notificationProtocol",2);write(owner,meta);
        }
        return meta;
    }
    private Map<String,Object> legacy(String owner,Map<String,Object> legacy,Set<String> ids) {
        String id=PageContent.id(legacy.get("id"));if(!ids.add(id))fail(409,"기존 일정 ID가 중복됩니다. 원본은 보존했습니다.");
        if(mapper.page(owner,PageContent.id(legacy.get("page")))==null)fail(409,"기존 일정의 페이지를 확인하세요. 원본은 보존했습니다.");
        var input=new LinkedHashMap<>(legacy);
        if(!input.containsKey("localStart")) {
            LocalDate date=CalendarRules.date(legacy.get("date"));String time=Objects.toString(legacy.getOrDefault("time","09:00"),"09:00");if(time.isBlank())time="09:00";
            try{var start=date.atTime(LocalTime.parse(time));input.put("localStart",start.toString());input.put("localEnd",start.plusHours(1).toString());input.put("startDate",date.toString());input.put("endDate",date.plusDays(1).toString());}catch(DateTimeException exception){fail(409,"기존 일정 시각을 확인하세요. 원본은 보존했습니다.");}
        }
        input.putIfAbsent("remindMinutes",-1);var event=CalendarRules.normalize(input);event.put("id",id);event.put("revision",1L);return event;
    }
    private void write(String owner,Map<String,Object> meta) {
        String payload=json.writeValueAsString(meta);if(payload.length()>2_000_000)fail(413,"일정 저장 한도를 초과했습니다.");var row=mapper.lockWorkspace(owner);mapper.writeMetadata(owner,((Number)row.get("revision")).longValue(),payload);engine.reconcile(owner,meta);
    }
    private void activePage(String owner,Object id){PageContent.id(id);if(!engine.pageActive(owner,id))fail(404,"페이지를 찾을 수 없습니다.");}
    private Map<String,Object> event(Map<String,Object> meta,String id){return ReminderEngine.list(meta.get("events")).stream().filter(e->id.equals(e.get("id"))).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"일정을 찾을 수 없습니다."));}
    private void revision(Map<String,Object> event,Object value){if(((Number)event.get("revision")).longValue()!=PageContent.revision(value))fail(409,"일정이 변경되었습니다. 작성 내용을 보관하고 다시 불러오세요.");}
    private void fields(Map<String,Object> body){for(String key:body.keySet())if(!Set.of("id","revision","scope","occurrence","newId","title","page","timezone","allDay","localStart","localEnd","startDate","endDate","frequency","interval","count","until","remindMinutes").contains(key))CalendarRules.bad("지원하지 않는 일정 필드입니다.");}
    public Map<String,Object> initialize(String owner){return load(owner);}
    public Map<String,Object> create(String owner,Map<String,Object> body) {
        var meta=load(owner);fields(body);activePage(owner,body.get("page"));var value=CalendarRules.normalize(body);String id=body.containsKey("id")?PageContent.id(body.get("id")):UUID.randomUUID().toString();value.put("id",id);
        for(var existing:ReminderEngine.list(meta.get("events")))if(id.equals(existing.get("id"))) {
            boolean equal=((Number)existing.get("revision")).longValue()==1;for(String key:value.keySet())if(!Set.of("revision","scope","occurrence").contains(key))equal&=Objects.equals(key.equals("firstOccurrence")?existing.getOrDefault(key,existing.get("startDate")):existing.get(key),value.get(key));
            if(equal)return existing;fail(409,"이미 사용한 일정 ID입니다.");
        }
        for(var group:ReminderEngine.list(meta.get("trash")))for(var deleted:ReminderEngine.list(group.get("events")))if(id.equals(deleted.get("id")))fail(409,"휴지통의 일정을 먼저 복원하세요.");
        value.remove("scope");value.remove("occurrence");value.put("revision",1L);value.put("createdAt",clock.instant().toString());value.put("updatedAt",value.get("createdAt"));
        var values=new ArrayList<>(ReminderEngine.list(meta.get("events")));values.add(value);meta.put("events",values);write(owner,meta);return value;
    }
    public Map<String,Object> read(String owner,String id){var meta=load(owner);var value=event(meta,PageContent.id(id));activePage(owner,value.get("page"));return value;}
    @SuppressWarnings("unchecked")
    public Map<String,Object> patch(String owner,String id,Map<String,Object> body) {
        var meta=load(owner);fields(body);var old=event(meta,PageContent.id(id));revision(old,body.get("revision"));
        String scope=Objects.toString(body.getOrDefault("scope","all"));if(!Set.of("all","single","following").contains(scope))CalendarRules.bad("수정 범위를 선택하세요.");
        var updated=new LinkedHashMap<>(old);var patch=new LinkedHashMap<>(body);for(String key:List.of("id","revision","scope","occurrence","newId"))patch.remove(key);
        if("following".equals(scope))return following(owner,meta,old,body,patch);
        if("single".equals(scope)) {
            LocalDate day=CalendarRules.date(body.get("occurrence"));var original=CalendarRules.occurrence(old,day);if(original==null)fail(404,"해당 발생이 없습니다.");
            for(String key:List.of("frequency","interval","count","until"))patch.remove(key);
            var input=new LinkedHashMap<>(original);input.putAll(patch);input.put("frequency","NONE");input.put("count",0);input.put("until","");input.remove("exceptions");input.remove("firstOccurrence");
            activePage(owner,input.get("page"));var exception=CalendarRules.normalize(input);exception.remove("exceptions");exception.remove("occurrence");exception.remove("firstOccurrence");
            var exceptions=new LinkedHashMap<>((Map<String,Object>)old.get("exceptions"));exceptions.put(day.toString(),exception);updated.put("exceptions",exceptions);
        } else {
            updated.putAll(patch);
            LocalDate anchor=CalendarRules.date(old.get("startDate"));
            LocalDate first=CalendarRules.date(old.getOrDefault("firstOccurrence",old.get("startDate")));
            LocalDate requested=Boolean.TRUE.equals(updated.get("allDay"))?CalendarRules.date(updated.get("startDate")):CalendarRules.local(updated.get("localStart")).toLocalDate();
            boolean ruleChanged=!sameScheduleValue("frequency",old.get("frequency"),updated.get("frequency"))||!sameScheduleValue("interval",old.get("interval"),updated.get("interval"));
            if(!requested.equals(anchor))updated.remove("firstOccurrence");
            else if(ruleChanged&&first.isAfter(anchor)){
                long days=ChronoUnit.DAYS.between(anchor,first);
                for(String key:List.of("localStart","localEnd"))updated.put(key,CalendarRules.local(updated.get(key)).plusDays(days).toString());
                for(String key:List.of("startDate","endDate"))updated.put(key,CalendarRules.date(updated.get(key)).plusDays(days).toString());
                updated.remove("firstOccurrence");
            }
            activePage(owner,updated.get("page"));updated=new LinkedHashMap<>(CalendarRules.normalize(updated));
            boolean changed=false;for(String key:List.of("timezone","allDay","localStart","localEnd","frequency","interval","count","until"))changed|=!Objects.equals(old.get(key),updated.get(key));
            if(changed)updated.put("exceptions",new LinkedHashMap<String,Object>());
        }
        updated.put("id",id);updated.put("revision",((Number)old.get("revision")).longValue()+1);updated.put("updatedAt",clock.instant().toString());
        var values=new ArrayList<>(ReminderEngine.list(meta.get("events")));values.set(values.indexOf(old),updated);meta.put("events",values);write(owner,meta);return updated;
    }
    @SuppressWarnings("unchecked")
    public void delete(String owner,String id,Map<String,Object> body) {
        var meta=load(owner);var event=event(meta,PageContent.id(id));revision(event,body.get("revision"));String scope=Objects.toString(body.getOrDefault("scope","all"));
        if("single".equals(scope)) {
            String date=CalendarRules.date(body.get("occurrence")).toString();if(!CalendarRules.member(event,LocalDate.parse(date)))fail(404,"해당 발생이 없습니다.");
            var exceptions=new LinkedHashMap<>((Map<String,Object>)event.get("exceptions"));exceptions.put(date,Map.of("cancelled",true));event.put("exceptions",exceptions);event.put("revision",((Number)event.get("revision")).longValue()+1);
        } else if("following".equals(scope)){
            LocalDate day=CalendarRules.date(body.get("occurrence"));if(!CalendarRules.member(event,day))fail(404,"해당 발생이 없습니다.");
            long before=CalendarRules.period(event,day)-CalendarRules.period(event,CalendarRules.date(event.getOrDefault("firstOccurrence",event.get("startDate"))));
            if(before==0){var values=new ArrayList<>(ReminderEngine.list(meta.get("events")));values.remove(event);meta.put("events",values);}else{truncate(event,day,before);event.put("revision",((Number)event.get("revision")).longValue()+1);event.put("updatedAt",clock.instant().toString());}
        } else if("all".equals(scope)){var values=new ArrayList<>(ReminderEngine.list(meta.get("events")));values.remove(event);meta.put("events",values);}else CalendarRules.bad("삭제 범위를 선택하세요.");
        write(owner,meta);
    }
    @SuppressWarnings("unchecked")
    private Map<String,Object> following(String owner,Map<String,Object> meta,Map<String,Object> old,Map<String,Object> body,Map<String,Object> patch){
        LocalDate day=CalendarRules.date(body.get("occurrence"));if("NONE".equals(old.get("frequency"))||CalendarRules.occurrence(old,day)==null)fail(404,"수정할 반복 발생이 없습니다.");
        long prior=CalendarRules.period(old,day)-CalendarRules.period(old,CalendarRules.date(old.getOrDefault("firstOccurrence",old.get("startDate"))));
        long days=ChronoUnit.DAYS.between(CalendarRules.date(old.get("startDate")),day);
        var scheduled=new LinkedHashMap<>(old);scheduled.put("localStart",LocalDateTime.parse(old.get("localStart").toString()).plusDays(days).toString());scheduled.put("localEnd",LocalDateTime.parse(old.get("localEnd").toString()).plusDays(days).toString());scheduled.put("startDate",day.toString());scheduled.put("endDate",CalendarRules.date(old.get("endDate")).plusDays(days).toString());
        var input=new LinkedHashMap<>(scheduled);input.putAll(patch);
        LocalDate requested=Boolean.TRUE.equals(input.get("allDay"))?CalendarRules.date(input.get("startDate")):CalendarRules.local(input.get("localStart")).toLocalDate();
        boolean rebase=!requested.equals(day)||!sameScheduleValue("frequency",old.get("frequency"),input.get("frequency"))||!sameScheduleValue("interval",old.get("interval"),input.get("interval"));
        if(!rebase){
            // Move edited occurrence values back onto the existing recurrence anchor, retaining month-end phase.
            for(String key:List.of("localStart","localEnd"))input.put(key,CalendarRules.local(input.get(key)).minusDays(days).toString());
            for(String key:List.of("startDate","endDate"))input.put(key,CalendarRules.date(input.get(key)).minusDays(days).toString());
            input.put("firstOccurrence",day.toString());
        }else input.remove("firstOccurrence");
        int count=((Number)old.get("count")).intValue();if(!patch.containsKey("count"))input.put("count",count==0?0:count-(int)prior);
        input.put("exceptions",new LinkedHashMap<String,Object>());activePage(owner,input.get("page"));var next=CalendarRules.normalize(input);
        String id=prior==0?old.get("id").toString():body.containsKey("newId")?PageContent.id(body.get("newId")):UUID.randomUUID().toString();
        if(prior>0){for(var e:ReminderEngine.list(meta.get("events")))if(id.equals(e.get("id")))fail(409,"이미 사용한 이후 일정 ID입니다.");for(var group:ReminderEngine.list(meta.get("trash")))for(var e:ReminderEngine.list(group.get("events")))if(id.equals(e.get("id")))fail(409,"휴지통 일정 ID입니다.");}
        next.put("id",id);next.put("revision",prior==0?((Number)old.get("revision")).longValue()+1:1L);next.put("createdAt",prior==0?old.getOrDefault("createdAt",clock.instant().toString()):clock.instant().toString());next.put("updatedAt",clock.instant().toString());
        var values=new ArrayList<>(ReminderEngine.list(meta.get("events")));
        if(prior==0)values.set(values.indexOf(old),next);else{truncate(old,day,prior);old.put("revision",((Number)old.get("revision")).longValue()+1);old.put("updatedAt",clock.instant().toString());values.add(next);}
        meta.put("events",values);
        // Inherit delivered occurrence markers without fabricating a second notification/delivery count.
        if(prior>0)for(var job:reminders.jobs(owner))if("event".equals(job.get("type"))&&old.get("id").equals(job.get("resource"))&&!Boolean.TRUE.equals(job.get("snoozed"))&&Set.of("DELIVERED","INHERITED").contains(job.get("state"))){LocalDate occurrence=LocalDate.parse(job.get("occurrence").toString());if(!occurrence.isBefore(day)&&CalendarRules.member(next,occurrence)){var marker=new LinkedHashMap<>(job);marker.put("id",ReminderEngine.key(owner+":event:"+id+":"+occurrence));marker.put("resource",id);marker.put("state","INHERITED");if(reminders.job(owner,marker.get("id").toString())==null)reminders.insertJob(marker);}}
        write(owner,meta);return next;
    }
    private boolean sameScheduleValue(String key,Object left,Object right){
        if(Set.of("localStart","localEnd").contains(key))return CalendarRules.local(left).equals(CalendarRules.local(right));
        if(key.equals("interval")&&left instanceof Number a&&right instanceof Number b)return Double.compare(a.doubleValue(),b.doubleValue())==0;
        return Objects.equals(left,right);
    }
    @SuppressWarnings("unchecked") private void truncate(Map<String,Object> event,LocalDate day,long count){
        if(((Number)event.get("count")).intValue()>0){event.put("count",(int)count);event.put("until","");}else event.put("until",day.minusDays(1).toString());
        var kept=new LinkedHashMap<String,Object>();for(var e:((Map<String,Object>)event.get("exceptions")).entrySet())if(e.getKey().compareTo(day.toString())<0)kept.put(e.getKey(),e.getValue());event.put("exceptions",kept);
    }
    public Map<String,Object> calendar(String owner,String from,String to,String timezone) {
        var meta=load(owner);LocalDate a=CalendarRules.date(from),b=CalendarRules.date(to);if(!b.isAfter(a)||ChronoUnit.DAYS.between(a,b)>94)CalendarRules.bad("조회 범위는 1~94일입니다.");
        ZoneId zone=CalendarRules.zone(timezone);Instant start=a.atStartOfDay(zone).toInstant(),end=b.atStartOfDay(zone).toInstant();var occurrences=new ArrayList<Map<String,Object>>();
        for(var event:ReminderEngine.list(meta.get("events")))if(engine.pageActive(owner,event.get("page")))for(var occurrence:CalendarRules.expand(event,start.minus(Duration.ofDays(2)),end.plus(Duration.ofDays(2)))) {
            boolean visible=Boolean.TRUE.equals(occurrence.get("allDay"))?LocalDate.parse(occurrence.get("startDate").toString()).isBefore(b)&&LocalDate.parse(occurrence.get("endDate").toString()).isAfter(a):Instant.parse(occurrence.get("start").toString()).isBefore(end)&&Instant.parse(occurrence.get("end").toString()).isAfter(start);
            if(visible&&engine.pageActive(owner,occurrence.get("page")))occurrences.add(occurrence);
        }
        occurrences.sort(Comparator.comparing(e->e.get("start").toString()));
        if(occurrences.size()>10000)fail(413,"조회 범위를 줄여 주세요.");
        var deadlines=new ArrayList<Map<String,Object>>();for(var task:ReminderEngine.list(meta.get("tasks"))) {
            String due=Objects.toString(task.get("due"),"");if(!due.isBlank()&&due.compareTo(from)>=0&&due.compareTo(to)<0&&engine.pageActive(owner,task.get("page")))deadlines.add(task);
        }
        return Map.of("events",meta.getOrDefault("events",List.of()),"occurrences",occurrences,"deadlines",deadlines,"timezone",timezone,"from",from,"to",to);
    }
    public List<Map<String,Object>> notifications(String owner){load(owner);return engine.notifications(owner);}
    public void readNotification(String owner,String id){load(owner);if(reminders.notification(owner,PageContent.id(id))==null)fail(404,"알림이 없습니다.");reminders.read(owner,id,clock.millis());}
    public void readAll(String owner){load(owner);reminders.readAll(owner,clock.millis());}
    public Map<String,Object> snooze(String owner,String id,Map<String,Object> body) {
        var meta=load(owner);var row=reminders.notification(owner,PageContent.id(id));if(row==null||row.get("reminder")==null)fail(404,"다시 알림 대상이 없습니다.");
        int minutes=CalendarRules.number(body.get("minutes"),1,1440);if(!Set.of(5,10,30,60,1440).contains(minutes))CalendarRules.bad("다시 알림 간격을 선택하세요.");
        String request=PageContent.id(body.get("requestId")),key=ReminderEngine.key(owner+":snooze:"+id+":"+request);var old=reminders.job(owner,key);
        if(old!=null){if(((Number)old.get("minutes")).intValue()!=minutes)fail(409,"다시 알림 요청 ID가 이미 사용되었습니다.");return old;}
        var source=reminders.job(owner,row.get("reminder").toString());if(source==null||engine.target(owner,meta,source)==null)fail(409,"삭제·완료·보류되었거나 알림을 끈 대상입니다.");
        var job=new LinkedHashMap<>(source);job.put("id",key);job.put("due",clock.instant().plusSeconds(minutes*60L).toEpochMilli());job.put("scheduled",job.get("due"));job.put("state","PENDING");job.put("attempts",0);job.put("snoozed",true);job.put("minutes",minutes);reminders.insertJob(job);reminders.read(owner,id,clock.millis());return job;
    }
    public Map<String,Object> activity(String owner,Map<String,Object> body) {
        var meta=load(owner);String id=PageContent.id(body.get("id"));var existing=reminders.notification(owner,id);if(existing!=null)return engine.notifications(owner).stream().filter(n->id.equals(n.get("id"))).findFirst().orElseThrow();
        Object page=body.get("page");if(page!=null&&!"".equals(page))activePage(owner,page);
        boolean privacy=!(meta.get("settings") instanceof Map<?,?> settings)||!Boolean.FALSE.equals(settings.get("notificationPrivacy"));
        var note=new LinkedHashMap<String,Object>();note.put("id",id);note.put("title",privacy?"워크스페이스 활동":CalendarRules.text(body.get("title"),300,true));note.put("text",privacy?"새로운 활동이 있습니다.":CalendarRules.text(body.getOrDefault("text",""),500,false));note.put("page",page);note.put("time",clock.instant().toString());note.put("kind","activity");note.put("read",false);engine.insertNotification(owner,note,null,clock.millis(),null);return note;
    }
    public Map<String,Object> retry(String owner,String id) {
        var meta=load(owner);var job=reminders.lockJob(owner,PageContent.id(id));if(job==null)fail(404,"예약이 없습니다.");
        if("PENDING".equals(job.get("state")))return job;
        if(!"FAILED".equals(job.get("state"))||engine.target(owner,meta,job)==null||ReminderEngine.number(job,"scheduled")<clock.instant().minus(Duration.ofDays(7)).toEpochMilli())fail(409,"재시도할 수 없는 예약입니다.");
        job.put("state","PENDING");job.put("attempts",0);job.put("due",Math.max(clock.millis(),ReminderEngine.number(job,"scheduled")));reminders.updateJob(job);return job;
    }
    public List<Map<String,Object>> jobs(String owner){load(owner);return reminders.jobs(owner);}
    public Map<String,Integer> importEvents(String owner,List<Map<String,Object>> incoming,String mode) {
        var meta=load(owner);var values=new ArrayList<>(ReminderEngine.list(meta.get("events")));int created=0,replaced=0,skipped=0;
        for(var input:incoming) {
            String id=PageContent.id(input.get("id"));
            for(var group:ReminderEngine.list(meta.get("trash")))for(var deleted:ReminderEngine.list(group.get("events")))if(id.equals(deleted.get("id")))fail(409,"휴지통 일정 ID입니다. 사본 추가를 선택하세요.");
            var old=values.stream().filter(e->id.equals(e.get("id"))).findFirst().orElse(null);
            if(old!=null&&"skip".equals(mode)){skipped++;continue;}
            if(old!=null&&"copy".equals(mode))fail(409,"사본 일정 ID가 이미 있습니다.");
            var clean=importEvent(owner,input);var exceptions=new LinkedHashMap<String,Object>();
            if(input.get("exceptions")!=null) {
                var raw=TransferFormat.object(input.get("exceptions"));if(raw.size()>1000)PageContent.bad();
                for(var entry:raw.entrySet()) {
                    var day=CalendarRules.date(entry.getKey());if(!CalendarRules.member(clean,day))CalendarRules.bad("반복 규칙 밖의 예외입니다.");
                    var value=TransferFormat.object(entry.getValue());
                    if(Boolean.TRUE.equals(value.get("cancelled")))exceptions.put(day.toString(),Map.of("cancelled",true));
                    else {var single=importEvent(owner,value);single.put("frequency","NONE");single.put("count",0);single.put("until","");single.remove("exceptions");single.remove("firstOccurrence");exceptions.put(day.toString(),single);}
                }
            }
            clean.put("exceptions",exceptions);clean.put("id",id);clean.put("revision",old==null?1L:((Number)old.get("revision")).longValue()+1);
            if(input.get("createdAt")!=null){try{clean.put("createdAt",Instant.parse(input.get("createdAt").toString()).toString());}catch(DateTimeException exception){PageContent.bad();}}
            clean.put("updatedAt",clock.instant().toString());
            if(old==null){values.add(clean);created++;}else{values.set(values.indexOf(old),clean);replaced++;}
        }
        meta.put("events",values);write(owner,meta);return Map.of("created",created,"replaced",replaced,"skipped",skipped);
    }
    private Map<String,Object> importEvent(String owner,Map<String,Object> input) {
        var clean=new LinkedHashMap<String,Object>();
        for(String field:List.of("title","page","timezone","allDay","localStart","localEnd","startDate","endDate","frequency","interval","count","until","remindMinutes","firstOccurrence"))if(input.containsKey(field))clean.put(field,input.get(field));
        if(!clean.containsKey("localStart")&&!Boolean.TRUE.equals(clean.get("allDay"))) {
            var day=CalendarRules.date(input.get("date"));String time=Objects.toString(input.getOrDefault("time","09:00"));if(time.isBlank())time="09:00";
            try{var start=day.atTime(LocalTime.parse(time));clean.put("localStart",start.toString());clean.put("localEnd",start.plusHours(1).toString());}catch(DateTimeException exception){PageContent.bad();}
        }
        activePage(owner,clean.get("page"));return CalendarRules.normalize(clean);
    }
    private void fail(int status,String text){throw new ResponseStatusException(HttpStatus.valueOf(status),text);}
}
