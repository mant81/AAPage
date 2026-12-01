package com.dimpage;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

@Configuration
class ReminderConfiguration {
    @Bean @ConditionalOnMissingBean(Clock.class) Clock reminderClock(){return Clock.systemUTC();}
}
@Configuration
@EnableScheduling
@ConditionalOnProperty(name="dimpage.scheduling.enabled",havingValue="true",matchIfMissing=true)
class SchedulingConfiguration {}
@Component
@ConditionalOnProperty(name="dimpage.reminders.enabled",havingValue="true",matchIfMissing=true)
class ReminderWorker {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(ReminderWorker.class);
    private final ReminderDelivery delivery;private final ReminderMapper mapper;private final Clock clock;private final OperationMonitor monitor;private final int maxBatches;
    ReminderWorker(ReminderDelivery delivery,ReminderMapper mapper,Clock clock,OperationMonitor monitor,
            @org.springframework.beans.factory.annotation.Value("${dimpage.reminders.max-batches:1}") int maxBatches){
        if(maxBatches<1||maxBatches>100)throw new IllegalArgumentException("Reminder max-batches must be 1 through 100");
        this.delivery=delivery;this.mapper=mapper;this.clock=clock;this.monitor=monitor;this.maxBatches=maxBatches;
    }
    @Scheduled(fixedDelayString="${dimpage.reminders.poll-ms:15000}",initialDelayString="${dimpage.reminders.initial-delay-ms:15000}")
    public void run(){boolean success=true;try{for(String owner:mapper.owners())try{delivery.refresh(owner);}catch(RuntimeException ignored){success=false;log.warn("Reminder planning failed for owner {}",owner);}
        var seen=new HashSet<Map.Entry<String,String>>();
        for(int batch=0;batch<maxBatches;batch++) {
            var due=mapper.due(clock.millis());if(due.isEmpty())break;boolean progress=false;
            for(var job:due) {
                String owner=job.get("owner").toString(),id=job.get("id").toString();if(!seen.add(Map.entry(owner,id)))continue;progress=true;
                try{delivery.deliver(owner,id);}catch(RuntimeException ignored){success=false;log.warn("Reminder delivery failed for job {}",id);try{delivery.failed(owner,id);}catch(RuntimeException deferred){}}
            }
            if(!progress)break;
        }
        }catch(RuntimeException failure){success=false;log.warn("Reminder scan failed");}finally{monitor.workerRun(success);}
    }
}
@Service
class ReminderDelivery {
    private final ReminderMapper mapper;private final PageMapper pages;private final ReminderEngine engine;private final Clock clock;
    ReminderDelivery(ReminderMapper mapper,PageMapper pages,ReminderEngine engine,Clock clock){this.mapper=mapper;this.pages=pages;this.engine=engine;this.clock=clock;}
    @Transactional public void refresh(String owner){var row=pages.lockWorkspace(owner);if(row!=null)engine.reconcile(owner,engine.parse(row.get("payload")));}
    @Transactional public void deliver(String owner,String id) {
        var workspace=pages.lockWorkspace(owner);if(workspace==null)return;
        var job=mapper.lockJob(owner,id);if(job==null||!"PENDING".equals(job.get("state"))||ReminderEngine.number(job,"due")>clock.millis())return;
        var meta=engine.parse(workspace.get("payload"));var source=mapper.activeOwner(owner)==0?null:engine.target(owner,meta,job);
        if(source==null){job.put("state","CANCELLED");mapper.updateJob(job);return;}
        if(ReminderEngine.number(job,"scheduled")<clock.instant().minus(Duration.ofDays(7)).toEpochMilli()){job.put("state","EXPIRED");mapper.updateJob(job);return;}
        String type=job.get("type").toString();boolean privacy=!(meta.get("settings") instanceof Map<?,?> settings)||!Boolean.FALSE.equals(settings.get("notificationPrivacy"));
        var note=new LinkedHashMap<String,Object>();note.put("id",id);note.put("title",privacy?(type.equals("event")?"일정 알림":"업무 알림"):source.get("title"));note.put("text","예약한 알림 시각입니다.");note.put("kind",type.equals("event")?"calendar-reminder":"task-reminder");note.put(type.equals("event")?"event":"task",job.get("resource"));note.put("page",source.get("page"));note.put("time",clock.instant().toString());note.put("occurrence",job.get("occurrence"));note.put("scheduledAt",Instant.ofEpochMilli(ReminderEngine.number(job,"scheduled")).toString());note.put("read",false);note.put("canSnooze",true);
        engine.insertNotification(owner,note,id,clock.millis(),null);job.put("state","DELIVERED");mapper.updateJob(job);
    }
    @Transactional public void failed(String owner,String id) {
        if(pages.lockWorkspace(owner)==null)return;var job=mapper.lockJob(owner,id);if(job==null||!"PENDING".equals(job.get("state")))return;
        int attempts=((Number)job.get("attempts")).intValue()+1;job.put("attempts",attempts);job.put("state",attempts>=5?"FAILED":"PENDING");job.put("due",clock.millis()+Math.min(3600,30L*(1L<<attempts))*1000);mapper.updateJob(job);
    }
}
