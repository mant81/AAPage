package com.dimpage;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.boot.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

/** Synthetic local load driver; not included in the production JAR. */
public final class ReminderLoadFixture {
    static final Instant BASE=Instant.parse("2026-12-01T00:00:00Z");
    static final Instant DUE=BASE.plusSeconds(60);
    static final ObjectMapper JSON=new ObjectMapper();
    static class LoadClock extends Clock {
        volatile boolean running=false;volatile long started;
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){if(!ZoneOffset.UTC.equals(zone))throw new IllegalArgumentException("UTC fixture only");return this;}
        public Instant instant(){return running?DUE.plusNanos(System.nanoTime()-started):BASE;}
        void release(){started=System.nanoTime();running=true;}
    }
    static class TimeConfiguration {
        @Bean @Primary LoadClock loadClock(){return new LoadClock();}
    }
    static String owner(int i){return UUID.nameUUIDFromBytes(("reminder-load-owner-"+i).getBytes(StandardCharsets.UTF_8)).toString();}
    static Map<String,Object> metadata(int i,boolean active){
        var value=new LinkedHashMap<String,Object>();value.put("taskProtocol",2);value.put("calendarProtocol",2);value.put("notificationProtocol",2);value.put("trash",List.of());value.put("vault",null);
        var tasks=new ArrayList<Map<String,Object>>();var events=new ArrayList<Map<String,Object>>();
        if(active){
            tasks.add(new LinkedHashMap<>(Map.of("id","t","revision",1,"page","p","title","PRIVATE-TASK-"+i,"status","예정","due","2026-12-01","reminderTime","00:06","timezone","UTC","remindMinutes",5)));
            var event=CalendarRules.normalize(new LinkedHashMap<>(Map.of("page","p","title","PRIVATE-EVENT-"+i,"timezone","UTC","localStart","2026-12-01T00:06:00","localEnd","2026-12-01T00:16:00","remindMinutes",5)));
            event.put("id","e");event.put("revision",1);events.add(event);
        }
        value.put("tasks",tasks);value.put("events",events);return value;
    }
    static void seed(String url,int active)throws Exception {
        try(var c=DriverManager.getConnection(url,"sa","")) {
            c.setAutoCommit(false);
            try(var users=c.prepareStatement("INSERT INTO dim_users(id,email,display_name,password_hash,verified_at) VALUES(?,?,?,'fixture-login-disabled',CURRENT_TIMESTAMP)");
                var workspaces=c.prepareStatement("INSERT INTO dim_workspaces(owner_id,payload,pages_protocol) VALUES(?,?,2)");
                var spaces=c.prepareStatement("INSERT INTO dim_spaces(owner_id,id,name,color,position,revision) VALUES(?,'s','synthetic','purple',0,1)");
                var pages=c.prepareStatement("INSERT INTO dim_pages(owner_id,id,space_id,title,body,page_json,revision,position,updated_at) VALUES(?,'p','s','synthetic','private fixture body',?,1,0,CURRENT_TIMESTAMP)")) {
                for(int i=0;i<10000;i++) {
                    String owner=owner(i);users.setString(1,owner);users.setString(2,"reminder-"+i+"@example.test");users.setString(3,"synthetic member");users.addBatch();
                    workspaces.setString(1,owner);workspaces.setString(2,JSON.writeValueAsString(metadata(i,i<active)));workspaces.addBatch();
                    spaces.setString(1,owner);spaces.addBatch();pages.setString(1,owner);pages.setString(2,JSON.writeValueAsString(Map.of("id","p","space","s","title","synthetic","body","private fixture body","content",Map.of("type","doc"),"tags",List.of(),"vaultRefs",List.of(),"schemaVersion",1,"updated",BASE.toString())));pages.addBatch();
                }
                users.executeBatch();workspaces.executeBatch();spaces.executeBatch();pages.executeBatch();c.commit();
            }catch(Exception e){c.rollback();throw e;}
        }
    }
    static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    static int count(JdbcTemplate db,String sql){return db.queryForObject(sql,Integer.class);}
    static double ms(long nano){return Math.round(nano/1_000_000d*100)/100d;}
    static double quantile(List<Long> values,double fraction){var sorted=new ArrayList<>(values);Collections.sort(sorted);return sorted.get((int)Math.ceil(sorted.size()*fraction)-1).doubleValue();}
    public static void main(String[] args)throws Exception {
        if(args.length!=2)throw new IllegalArgumentException("New owned directory and ratio required");
        int ratio=Integer.parseInt(args[1]);if(!Set.of(1,10,100).contains(ratio))throw new IllegalArgumentException("Ratio must be 1/10/100");
        Path root=Path.of(args[0]).toRealPath(),tmp=Path.of(System.getProperty("java.io.tmpdir")).toRealPath();
        if(!root.getParent().equals(tmp)||!root.getFileName().toString().startsWith("dimpage-reminder-load-"))throw new IllegalArgumentException("New owned fixture directory required");
        try(var entries=Files.list(root)){if(entries.findAny().isPresent())throw new IllegalArgumentException("Empty fixture directory required");}
        String url="jdbc:h2:file:"+root.resolve("db")+";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE";
        try(var context=new SpringApplicationBuilder(DimPageApplication.class,TimeConfiguration.class).web(WebApplicationType.NONE).profiles("maintenance").run(
                "--spring.datasource.url="+url,"--spring.datasource.username=sa","--spring.datasource.password=",
                "--dimpage.scheduling.enabled=false","--dimpage.reminders.enabled=true","--dimpage.reminders.max-batches=100",
                "--dimpage.retention.enabled=false","--dimpage.push.enabled=false","--dimpage.mail.mode=file",
                "--dimpage.mail.directory="+root.resolve("outbox"),"--spring.main.banner-mode=off","--logging.level.root=WARN")) {
            int active=ratio*100;seed(url,active);var db=context.getBean(JdbcTemplate.class);var worker=context.getBean(ReminderWorker.class);var clock=context.getBean(LoadClock.class);
            long started=System.nanoTime();worker.run();double planningMs=ms(System.nanoTime()-started);
            require(count(db,"SELECT COUNT(*) FROM dim_reminders")==active*2,"Planned count mismatch");
            require(count(db,"SELECT COUNT(*) FROM dim_notifications")==0,"Premature delivery");
            worker.run();require(count(db,"SELECT COUNT(*) FROM dim_reminders")==active*2,"Repeated planning duplicated jobs");
            var completed=metadata(0,true);ReminderEngine.list(completed.get("tasks")).getFirst().put("status","완료");
            db.update("UPDATE dim_workspaces SET payload=? WHERE owner_id=?",JSON.writeValueAsString(completed),owner(0));
            db.update("UPDATE dim_pages SET deleted_group='fixture-trash' WHERE owner_id=?",owner(1));
            db.update("UPDATE dim_users SET status='SUSPENDED' WHERE id=?",owner(2));
            clock.release();long drainStart=System.nanoTime();int polls=0,maxDeliveredPerPoll=0;var pollTimes=new ArrayList<Double>();
            do {
                int before=count(db,"SELECT COUNT(*) FROM dim_notifications");long pollStart=System.nanoTime();worker.run();pollTimes.add(ms(System.nanoTime()-pollStart));polls++;
                int delivered=count(db,"SELECT COUNT(*) FROM dim_notifications")-before;require(delivered<=10000,"Batch budget exceeded");maxDeliveredPerPoll=Math.max(maxDeliveredPerPoll,delivered);
                if(polls>active*2/100+3)throw new AssertionError("Drain stalled");
            }while(count(db,"SELECT COUNT(*) FROM dim_reminders WHERE state='PENDING'")>0);
            double drainMs=ms(System.nanoTime()-drainStart);int expected=active*2-5;
            require(count(db,"SELECT COUNT(*) FROM dim_notifications")==expected,"Delivered notification count mismatch");
            require(count(db,"SELECT COUNT(*) FROM dim_reminders WHERE state='DELIVERED'")==expected,"Delivered state mismatch");
            require(count(db,"SELECT COUNT(*) FROM dim_reminders WHERE state='CANCELLED'")==5,"Cancellation count mismatch");
            require(count(db,"SELECT COUNT(*) FROM dim_reminders WHERE attempts<>0")==0,"Unexpected retry");
            require(count(db,"SELECT COUNT(*) FROM dim_notifications n JOIN dim_reminders r ON r.owner_id=n.owner_id AND r.id=n.reminder_id WHERE r.state='DELIVERED'")==expected,"Notification/job owner mismatch");
            require(db.queryForObject("SELECT COUNT(*) FROM dim_notifications WHERE owner_id=?",Integer.class,owner(0))==1,"Completed task notified");
            require(db.queryForObject("SELECT COUNT(*) FROM dim_notifications WHERE owner_id IN (?,?)",Integer.class,owner(1),owner(2))==0,"Deleted/suspended source notified");
            require(count(db,"SELECT COUNT(*) FROM (SELECT owner_id FROM dim_notifications GROUP BY owner_id HAVING COUNT(*)=2) counts")==active-3,"Per-owner distribution mismatch");
            var delays=new ArrayList<Long>();
            db.query("SELECT owner_id,notification_json,created_ms,reminder_id FROM dim_notifications",rs->{
                var note=JSON.readValue(rs.getString("notification_json"),Map.class);String owner=rs.getString("owner_id");String id=rs.getString("reminder_id");
                require(owner.equals(owner(0))?"calendar-reminder".equals(note.get("kind")):!Set.of(owner(1),owner(2)).contains(owner),"Cancelled owner received notification");
                require(id.equals(note.get("id"))&&"p".equals(note.get("page")),"Notification identity mismatch");
                require(!JSON.writeValueAsString(note).contains("PRIVATE-"),"Private title leaked");
                require(Set.of("일정 알림","업무 알림").contains(note.get("title")),"Privacy title mismatch");
                long lag=rs.getLong("created_ms")-DUE.toEpochMilli();require(lag>=0,"Negative processing lag");delays.add(lag);
            });
            int before=count(db,"SELECT COUNT(*) FROM dim_notifications");worker.run();require(count(db,"SELECT COUNT(*) FROM dim_notifications")==before,"Repeated worker duplicated notifications");
            require(((Number)context.getBean(OperationMonitor.class).worker().get("failedRuns")).longValue()==0,"Worker reported failures");
            var result=new LinkedHashMap<String,Object>();result.put("users",10000);result.put("activePercent",ratio);result.put("activeUsers",active);result.put("planned",active*2);result.put("delivered",expected);result.put("cancelled",5);result.put("maxBatches",100);result.put("planningMs",planningMs);result.put("acceleratedDrainMs",drainMs);result.put("drainPolls",polls);result.put("maxDeliveredPerPoll",maxDeliveredPerPoll);result.put("pollMs",pollTimes);result.put("processingLagP50Ms",quantile(delays,.5));result.put("processingLagP95Ms",quantile(delays,.95));result.put("processingLagMaxMs",Collections.max(delays));result.put("unexpectedRetries",0);result.put("duplicateNotifications",0);
            System.out.println("REMINDER_LOAD_RESULT="+JSON.writeValueAsString(result));
        }
    }
}
