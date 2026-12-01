package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:calendar-domain;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.reminders.enabled=false"})
@Import(CalendarDomainTest.TimeConfiguration.class)
class CalendarDomainTest {
    static class MutableClock extends Clock {
        final AtomicReference<Instant> instant=new AtomicReference<>(Instant.parse("2026-03-01T00:00:00Z"));
        public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return instant.get();}
        void at(String time){instant.set(Instant.parse(time));}void advance(long seconds){instant.updateAndGet(i->i.plusSeconds(seconds));}
    }
    @TestConfiguration static class TimeConfiguration {@Bean @Primary MutableClock testClock(){return new MutableClock();}}
    @Autowired MutableClock clock;@Autowired CalendarService calendar;@Autowired TaskService tasks;@Autowired PageService pages;@Autowired WorkspaceMapper users;@Autowired ReminderMapper reminders;@Autowired ReminderDelivery delivery;
    @MockitoSpyBean ReminderEngine engine;
    final ObjectMapper json=new ObjectMapper();
    @BeforeEach void resetClock(){clock.at("2026-03-01T00:00:00Z");}
    String account(){String id=UUID.randomUUID().toString();users.insertUser(Map.of("id",id,"email",id+"@example.test","name","일정 검증","passwordHash","unused-fixture"));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"notifications\":[],\"trash\":[]}");return id;}
    String page(String owner){return pages.create(owner,Map.of("space","s","title","비공개 제목","body","DO-NOT-EXPOSE-BODY")).get("id").toString();}
    String id(Map<String,Object> value){return value.get("id").toString();}long rev(Map<String,Object> value){return ((Number)value.get("revision")).longValue();}
    void status(int code,Runnable call){assertEquals(code,assertThrows(ResponseStatusException.class,call::run).getStatusCode().value());}
    Map<String,Object> event(String page,String start,String end){return new LinkedHashMap<>(Map.of("page",page,"title","비공개 일정","timezone","UTC","localStart",start,"localEnd",end,"remindMinutes",5));}
    @SuppressWarnings("unchecked") List<Map<String,Object>> occurrences(String owner,String from,String to,String zone){return (List<Map<String,Object>>)calendar.calendar(owner,from,to,zone).get("occurrences");}
    @Test void migratesLegacyEventsAndNotificationsAndRejectsWholeReplacement(){
        String owner=account(),page=page(owner);pages.saveMetadata(owner,0,Map.of("events",List.of(Map.of("id","old","page",page,"title","기존 일정","date","2026-03-02","time","09:30","timezone","Asia/Seoul")),"notifications",List.of(Map.of("id","old-note","title","이전 알림","text","보존","page",page,"time","2026-02-01T00:00:00Z","read",true))));
        var loaded=calendar.read(owner,"old");assertEquals("2026-03-02T00:30:00Z",loaded.get("start"));assertEquals("2026-03-02T01:30:00Z",loaded.get("end"));assertEquals(-1,loaded.get("remindMinutes"));assertEquals(1,calendar.notifications(owner).size());assertEquals(true,calendar.notifications(owner).getFirst().get("read"));
        long version=((Number)users.load(owner).get("revision")).longValue();calendar.initialize(owner);assertEquals(version,((Number)users.load(owner).get("revision")).longValue());
        status(409,()->pages.saveMetadata(owner,version,Map.of("events",List.of())));status(409,()->pages.saveMetadata(owner,version,Map.of("notifications",List.of())));
    }
    @Test void badLegacyMigrationRollsBackAllStorage(){
        String owner=account(),page=page(owner);pages.saveMetadata(owner,0,Map.of("events",List.of(Map.of("id","bad","page",page,"date","invalid")),"notifications",List.of(Map.of("id","note","title","원본"))));
        String original=users.load(owner).get("payload").toString();assertThrows(ResponseStatusException.class,()->calendar.initialize(owner));assertEquals(original,users.load(owner).get("payload"));assertEquals(0,reminders.notifications(owner).size());
        String duplicate=account();page(duplicate);var note=Map.of("id","same-note","title","원본 알림");pages.saveMetadata(duplicate,0,Map.of("notifications",List.of(note,note)));
        String before=users.load(duplicate).get("payload").toString();status(409,()->calendar.initialize(duplicate));assertEquals(before,users.load(duplicate).get("payload"));assertEquals(0,reminders.notifications(duplicate).size());
    }
    @Test void resolvesDstGapsOverlapsAndPreservesWallClockRecurrence(){
        String owner=account(),page=page(owner);var bad=event(page,"2026-03-08T02:30","2026-03-08T03:30");bad.put("timezone","America/New_York");status(400,()->calendar.create(owner,bad));
        var input=event(page,"2026-03-07T02:30","2026-03-07T03:30");input.put("timezone","America/New_York");input.put("frequency","DAILY");input.put("count",3);calendar.create(owner,input);
        var result=occurrences(owner,"2026-03-07","2026-03-10","America/New_York");assertEquals(3,result.size());assertEquals("2026-03-08T07:30:00Z",result.get(1).get("start"));assertEquals("2026-03-08T08:30:00Z",result.get(1).get("end"));assertEquals("2026-03-09T06:30:00Z",result.get(2).get("start"));
        var overlap=event(page,"2026-11-01T01:30","2026-11-01T02:30");overlap.put("timezone","America/New_York");assertEquals("2026-11-01T05:30:00Z",calendar.create(owner,overlap).get("start"));
    }
    @Test void monthEndAllDayAndCrossZoneViewsUseDatesCorrectly(){
        String owner=account(),page=page(owner);var input=new LinkedHashMap<String,Object>(Map.of("page",page,"title","월말","timezone","America/New_York","allDay",true,"startDate","2026-01-31","endDate","2026-02-01","frequency","MONTHLY","count",3));calendar.create(owner,input);
        assertEquals(List.of("2026-01-31","2026-02-28","2026-03-31"),occurrences(owner,"2026-01-01","2026-04-01","UTC").stream().map(e->e.get("occurrence")).toList());
        var all=new LinkedHashMap<String,Object>(Map.of("page",page,"title","DST 종일","timezone","America/New_York","allDay",true,"startDate","2026-03-08","endDate","2026-03-09"));var saved=calendar.create(owner,all);assertEquals(23,Duration.between(Instant.parse(saved.get("start").toString()),Instant.parse(saved.get("end").toString())).toHours());
        assertEquals(1,occurrences(owner,"2026-03-08","2026-03-09","Asia/Seoul").size());
        var bounded=event(page,"2026-03-01T09:00","2026-03-01T10:00");bounded.put("frequency","DAILY");bounded.put("interval",2);bounded.put("until","2026-03-05");var daily=calendar.create(owner,bounded);
        assertEquals(List.of("2026-03-01","2026-03-03","2026-03-05"),occurrences(owner,"2026-03-01","2026-03-31","UTC").stream().filter(e->id(daily).equals(e.get("id"))).map(e->e.get("occurrence")).toList());
        var invalid=new LinkedHashMap<>(bounded);invalid.put("count",2);status(400,()->calendar.create(owner,invalid));
        var interval=event(page,"2026-03-01T13:00","2026-03-01T14:00");interval.put("frequency","WEEKLY");interval.put("interval",2);interval.put("count",2);var weekly=calendar.create(owner,interval);
        assertEquals(List.of("2026-03-01","2026-03-15"),occurrences(owner,"2026-03-01","2026-03-31","UTC").stream().filter(e->id(weekly).equals(e.get("id"))).map(e->e.get("occurrence")).toList());
    }
    @Test void singleChangesCanMoveOutsideOriginalRangeAndWholeScheduleChangesResetExceptions(){
        String owner=account(),page=page(owner);var input=event(page,"2026-03-01T10:00","2026-03-01T11:00");input.put("frequency","WEEKLY");input.put("count",3);var saved=calendar.create(owner,input);
        var changed=calendar.patch(owner,id(saved),Map.of("revision",1,"scope","single","occurrence","2026-03-08","localStart","2026-06-01T12:00","localEnd","2026-06-01T13:00","title","이동한 발생"));
        assertEquals(2,occurrences(owner,"2026-03-01","2026-03-20","UTC").size());assertEquals("2026-03-08",occurrences(owner,"2026-06-01","2026-06-02","UTC").getFirst().get("occurrence"));
        calendar.delete(owner,id(saved),Map.of("revision",rev(changed),"scope","single","occurrence","2026-03-15"));assertEquals(1,occurrences(owner,"2026-03-01","2026-03-20","UTC").size());
        var renamed=calendar.patch(owner,id(saved),Map.of("revision",3,"scope","all","title","전체 이름"));assertEquals(2,((Map<?,?>)renamed.get("exceptions")).size());
        var reset=calendar.patch(owner,id(saved),Map.of("revision",4,"scope","all","frequency","DAILY"));assertEquals(0,((Map<?,?>)reset.get("exceptions")).size());assertEquals(3,occurrences(owner,"2026-03-01","2026-03-20","UTC").size());
        String linkedPage=page(owner);calendar.patch(owner,id(saved),Map.of("revision",5,"scope","single","occurrence","2026-03-02","page",linkedPage));
        var group=pages.deletePage(owner,linkedPage,Map.of("revision",1));assertEquals(2,occurrences(owner,"2026-03-01","2026-03-20","UTC").size());pages.restoreTrash(owner,id(group));assertEquals(3,occurrences(owner,"2026-03-01","2026-03-20","UTC").size());
    }
    @Test void ownerIsolationEventCasAndCreateRetries(){
        String owner=account(),other=account(),page=page(owner);var body=event(page,"2026-03-01T10:00","2026-03-01T11:00");body.put("id","stable-create");var a=calendar.create(owner,body);assertEquals(id(a),id(calendar.create(owner,body)));var b=calendar.create(owner,event(page,"2026-03-02T10:00","2026-03-02T11:00"));
        calendar.patch(owner,id(a),Map.of("revision",1,"title","새 이름"));calendar.patch(owner,id(b),Map.of("revision",1,"title","별도 변경"));status(409,()->calendar.patch(owner,id(a),Map.of("revision",1,"title","이전 변경")));
        status(404,()->calendar.read(other,id(a)));status(404,()->calendar.create(other,body));status(404,()->calendar.delete(other,id(a),Map.of("revision",2)));status(400,()->calendar.calendar(owner,"2026-01-01","2026-12-31","UTC"));
    }
    @Test void deliveryIsAtomicAndConcurrentWorkersProduceOneNotification() throws Exception {
        String owner=account(),page=page(owner);calendar.create(owner,event(page,"2026-03-01T00:10","2026-03-01T01:10"));var job=reminders.jobs(owner).getFirst();clock.advance(360);
        try(var pool=Executors.newFixedThreadPool(2)){var a=pool.submit(()->delivery.deliver(owner,id(job)));var b=pool.submit(()->delivery.deliver(owner,id(job)));a.get();b.get();}
        var notes=calendar.notifications(owner);assertEquals(1,notes.size());assertEquals("일정 알림",notes.getFirst().get("title"));assertFalse(json.writeValueAsString(notes).contains("DO-NOT-EXPOSE-BODY"));assertEquals("DELIVERED",reminders.job(owner,id(job)).get("state"));
        calendar.readNotification(owner,id(notes.getFirst()));assertEquals(true,calendar.notifications(owner).getFirst().get("read"));
    }
    @Test void snoozeIsPersistentIdempotentAndCancelledByDeletingOccurrence(){
        String owner=account(),page=page(owner);var event=calendar.create(owner,event(page,"2026-03-01T00:10","2026-03-01T01:10"));var job=reminders.jobs(owner).getFirst();clock.advance(360);delivery.deliver(owner,id(job));
        var first=calendar.snooze(owner,id(job),Map.of("minutes",5,"requestId","retry-one"));delivery.refresh(owner);assertEquals("PENDING",reminders.job(owner,id(first)).get("state"));clock.advance(1);assertEquals(id(first),id(calendar.snooze(owner,id(job),Map.of("minutes",5,"requestId","retry-one"))));status(409,()->calendar.snooze(owner,id(job),Map.of("minutes",10,"requestId","retry-one")));
        clock.advance(300);delivery.deliver(owner,id(first));assertEquals(2,calendar.notifications(owner).size());var pending=calendar.snooze(owner,id(first),Map.of("minutes",10,"requestId","second"));calendar.delete(owner,id(event),Map.of("revision",1,"scope","all"));assertEquals("CANCELLED",reminders.job(owner,id(pending)).get("state"));status(409,()->calendar.snooze(owner,id(job),Map.of("minutes",5,"requestId","after-delete")));
    }
    @Test void taskCompletionAndTrashCancelThenRestoreFutureJobs(){
        String owner=account(),page=page(owner);calendar.initialize(owner);var task=tasks.create(owner,Map.of("page",page,"title","마감 업무","due","2026-03-01","timezone","UTC","reminderTime","00:10","remindMinutes",5));var job=reminders.jobs(owner).getFirst();tasks.patch(owner,id(task),Map.of("revision",1,"status","완료"));assertEquals("CANCELLED",reminders.job(owner,id(job)).get("state"));
        tasks.patch(owner,id(task),Map.of("revision",2,"status","예정"));assertEquals("PENDING",reminders.job(owner,id(job)).get("state"));var group=pages.deletePage(owner,page,Map.of("revision",1));assertEquals("CANCELLED",reminders.job(owner,id(job)).get("state"));pages.restoreTrash(owner,id(group));assertEquals("PENDING",reminders.job(owner,id(job)).get("state"));
    }
    @Test void failuresRollbackAndBackoffSurvivesReconciliation(){
        String owner=account(),page=page(owner);calendar.create(owner,event(page,"2026-03-01T00:10","2026-03-01T01:10"));var job=reminders.jobs(owner).getFirst();clock.advance(360);
        doAnswer(invocation->{invocation.callRealMethod();throw new IllegalStateException("owned-test-failure-after-insert");}).when(engine).insertNotification(eq(owner),anyMap(),anyString(),anyLong(),isNull());
        assertThrows(IllegalStateException.class,()->delivery.deliver(owner,id(job)));assertEquals(0,reminders.notifications(owner).size());assertEquals("PENDING",reminders.job(owner,id(job)).get("state"));
        delivery.failed(owner,id(job));long retry=ReminderEngine.number(reminders.job(owner,id(job)),"due");delivery.refresh(owner);assertEquals(1,reminders.job(owner,id(job)).get("attempts"));assertEquals(retry,ReminderEngine.number(reminders.job(owner,id(job)),"due"));
        doCallRealMethod().when(engine).insertNotification(eq(owner),anyMap(),anyString(),anyLong(),isNull());clock.advance(61);delivery.deliver(owner,id(job));assertEquals(1,reminders.notifications(owner).size());
    }
    @Test void retryLimitManualRetryAndOutageExpiryAreExplicit(){
        String owner=account(),page=page(owner);calendar.create(owner,event(page,"2026-03-01T00:10","2026-03-01T01:10"));var job=reminders.jobs(owner).getFirst();for(int i=0;i<5;i++)delivery.failed(owner,id(job));assertEquals("FAILED",reminders.job(owner,id(job)).get("state"));delivery.refresh(owner);assertEquals("FAILED",reminders.job(owner,id(job)).get("state"));
        calendar.retry(owner,id(job));assertEquals(0,reminders.job(owner,id(job)).get("attempts"));assertEquals("PENDING",reminders.job(owner,id(job)).get("state"));clock.advance(8*86400);delivery.refresh(owner);assertEquals("EXPIRED",reminders.job(owner,id(job)).get("state"));assertEquals(0,calendar.notifications(owner).size());
    }
    @Test void privacyProjectionAndOtherUsersCannotReadSnoozeOrRetry(){
        String owner=account(),other=account(),page=page(owner);calendar.initialize(owner);long version=((Number)users.load(owner).get("revision")).longValue();pages.saveMetadata(owner,version,Map.of("settings",Map.of("notificationPrivacy",false)));
        calendar.create(owner,event(page,"2026-03-01T00:10","2026-03-01T01:10"));var job=reminders.jobs(owner).getFirst();clock.advance(360);delivery.deliver(owner,id(job));assertEquals("비공개 일정",calendar.notifications(owner).getFirst().get("title"));
        version=((Number)users.load(owner).get("revision")).longValue();pages.saveMetadata(owner,version,Map.of("settings",Map.of("notificationPrivacy",true)));assertEquals("일정 알림",calendar.notifications(owner).getFirst().get("title"));assertEquals(0,calendar.notifications(other).size());
        status(404,()->calendar.snooze(other,id(job),Map.of("minutes",5,"requestId","foreign")));status(404,()->calendar.readNotification(other,id(job)));status(404,()->calendar.retry(other,id(job)));
    }
}
