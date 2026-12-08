package com.dimpage;

import java.time.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class ReminderEngine {
    private final ReminderMapper reminders;private final PageMapper pages;private final Clock clock;
    private final ObjectMapper json=new ObjectMapper();
    public ReminderEngine(ReminderMapper reminders,PageMapper pages,Clock clock){this.reminders=reminders;this.pages=pages;this.clock=clock;}
    @SuppressWarnings("unchecked") Map<String,Object> parse(Object value){return json.readValue(value.toString(),Map.class);}
    @SuppressWarnings("unchecked") static List<Map<String,Object>> list(Object value){return value instanceof List<?>?(List<Map<String,Object>>)value:List.of();}
    static String key(String value){return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)).toString();}
    static long number(Map<String,Object> value,String field){return ((Number)value.get(field)).longValue();}
    boolean pageActive(String owner,Object id){if(!(id instanceof String))return false;var row=pages.page(owner,id.toString());return row!=null&&row.get("group")==null;}
    Map<String,Object> target(String owner,Map<String,Object> meta,Map<String,Object> job) {
        String type=job.get("type").toString();
        for(var source:list(meta.get(type.equals("event")?"events":"tasks")))if(Objects.equals(source.get("id"),job.get("resource"))&&pageActive(owner,source.get("page"))) {
            if(type.equals("event")){try{var occurrence=CalendarRules.occurrence(source,LocalDate.parse(job.get("occurrence").toString()));return occurrence!=null&&pageActive(owner,occurrence.get("page"))&&((Number)occurrence.get("remindMinutes")).intValue()>=0?occurrence:null;}catch(DateTimeException e){return null;}}
            if(((Number)source.getOrDefault("remindMinutes",-1)).intValue()<0||Set.of("완료","보류").contains(source.getOrDefault("status","예정"))||!Objects.equals(source.get("due"),job.get("occurrence")))return null;
            return source;
        }
        return null;
    }
    public void reconcile(String owner,Map<String,Object> meta) {
        if(!Integer.valueOf(2).equals(meta.get("calendarProtocol")))return;
        Instant now=clock.instant();var planned=new LinkedHashMap<String,Map<String,Object>>();
        for(var event:list(meta.get("events")))if(pageActive(owner,event.get("page")))
            for(var occurrence:CalendarRules.expand(event,now.minus(Duration.ofDays(7)),now.plus(Duration.ofDays(62)))) {
                int lead=((Number)occurrence.get("remindMinutes")).intValue();if(lead<0||!pageActive(owner,occurrence.get("page")))continue;
                plan(owner,planned,"event",event.get("id").toString(),occurrence.get("occurrence").toString(),Instant.parse(occurrence.get("start").toString()),lead);
            }
        for(var task:list(meta.get("tasks")))if(pageActive(owner,task.get("page"))&&!Set.of("완료","보류").contains(task.getOrDefault("status","예정"))) {
            int lead=((Number)task.getOrDefault("remindMinutes",-1)).intValue();String due=Objects.toString(task.get("due"),"");
            if(lead<0||due.isEmpty())continue;
            Instant start=LocalDate.parse(due).atTime(LocalTime.parse(task.getOrDefault("reminderTime","09:00").toString())).atZone(ZoneId.of(task.getOrDefault("timezone","Asia/Seoul").toString())).toInstant();
            if(start.isAfter(now.minus(Duration.ofDays(7)))&&start.isBefore(now.plus(Duration.ofDays(62))))plan(owner,planned,"task",task.get("id").toString(),due,start,lead);
        }
        var existing=new HashMap<String,Map<String,Object>>();for(var job:reminders.jobs(owner))existing.put(job.get("id").toString(),job);
        for(var plan:planned.values()) {
            var old=existing.get(plan.get("id").toString());
            if(old==null){if(number(plan,"due")>=now.toEpochMilli())reminders.insertJob(plan);}
            else if(!Set.of("DELIVERED","EXPIRED","INHERITED").contains(old.get("state"))) {
                boolean changed=number(old,"start")!=number(plan,"start")||number(old,"scheduled")!=number(plan,"scheduled");
                if(changed||"CANCELLED".equals(old.get("state"))) {
                    plan.put("state",number(plan,"due")<now.toEpochMilli()?"CANCELLED":"PENDING");reminders.updateJob(plan);
                }
            }
        }
        for(var job:existing.values()) {
            boolean valid=target(owner,meta,job)!=null;
            if(Set.of("PENDING","FAILED").contains(job.get("state"))&&(!valid||(!Boolean.TRUE.equals(job.get("snoozed"))&&!planned.containsKey(job.get("id"))))) {
                job.put("state",valid&&number(job,"scheduled")<now.minus(Duration.ofDays(7)).toEpochMilli()?"EXPIRED":"CANCELLED");reminders.updateJob(job);
            }
        }
        for(var row:reminders.notifications(owner))if(row.get("readAt")==null) {
            var note=parse(row.get("json"));boolean taskReminder="task-reminder".equals(note.get("kind"));
            if(row.get("reminder")!=null){var job=existing.get(row.get("reminder").toString());if(job!=null&&target(owner,meta,job)==null)reminders.removeUnread(owner,row.get("id").toString());}
            else if(taskReminder){boolean active=false;for(var task:list(meta.get("tasks")))if(Objects.equals(task.get("id"),note.get("task"))&&!Set.of("완료","보류").contains(task.getOrDefault("status","예정"))&&pageActive(owner,task.get("page")))active=true;if(!active)reminders.removeUnread(owner,row.get("id").toString());}
        }
    }
    private void plan(String owner,Map<String,Map<String,Object>> planned,String type,String resource,String occurrence,Instant start,int minutes) {
        var job=new LinkedHashMap<String,Object>();String id=key(owner+":"+type+":"+resource+":"+occurrence);
        job.put("owner",owner);job.put("id",id);job.put("type",type);job.put("resource",resource);job.put("occurrence",occurrence);job.put("start",start.toEpochMilli());job.put("due",start.minusSeconds(minutes*60L).toEpochMilli());job.put("scheduled",job.get("due"));job.put("state","PENDING");job.put("attempts",0);job.put("snoozed",false);job.put("minutes",0);planned.put(id,job);
    }
    public List<Map<String,Object>> notifications(String owner) {
        var workspace=pages.lockWorkspace(owner);var meta=workspace==null?Map.<String,Object>of():parse(workspace.get("payload"));
        boolean privacy=!(meta.get("settings") instanceof Map<?,?> settings)||!Boolean.FALSE.equals(settings.get("notificationPrivacy"));
        var result=new ArrayList<Map<String,Object>>();for(var row:reminders.notifications(owner)){var note=parse(row.get("json"));note.put("read",row.get("readAt")!=null);
            if(row.get("reminder")!=null){var job=reminders.job(owner,row.get("reminder").toString());note.put("canSnooze",job!=null&&target(owner,meta,job)!=null);}
            if(privacy){note.put("title","calendar-reminder".equals(note.get("kind"))?"일정 알림":"task-reminder".equals(note.get("kind"))?"업무 알림":"워크스페이스 알림");note.put("text","새로운 알림이 있습니다.");}
            result.add(note);}return result;
    }
    void insertNotification(String owner,Map<String,Object> note,String reminder,long created,Long readAt) {
        var row=new LinkedHashMap<String,Object>();row.put("owner",owner);row.put("id",PageContent.id(note.get("id")));row.put("reminder",reminder);row.put("json",json.writeValueAsString(note));row.put("created",created);row.put("readAt",readAt);reminders.insertNotification(row);
    }
}
