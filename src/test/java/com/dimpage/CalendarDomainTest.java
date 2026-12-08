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
    @Test void followingSplitPreservesMonthEndPhaseAndEarlierExceptions(){
        String owner=account(),page=page(owner);var input=event(page,"2027-01-31T09:00","2027-01-31T10:00");input.put("frequency","MONTHLY");input.put("count",5);var original=calendar.create(owner,input);
        calendar.patch(owner,id(original),Map.of("revision",1,"scope","single","occurrence","2027-01-31","title","이전 예외"));calendar.patch(owner,id(original),Map.of("revision",2,"scope","single","occurrence","2027-03-31","title","제거할 이후 예외"));
        var next=calendar.patch(owner,id(original),Map.of("revision",3,"scope","following","occurrence","2027-02-28","title","이후 제목","newId","monthly-following"));assertEquals("2027-02-28",next.get("firstOccurrence"));assertEquals(4,next.get("count"));assertEquals("2027-01-31T09:00",next.get("localStart"));
        var visible=occurrences(owner,"2027-01-01","2027-04-01","UTC");assertEquals(List.of("2027-01-31","2027-02-28","2027-03-31"),visible.stream().map(e->e.get("occurrence")).toList());assertEquals("이전 예외",visible.getFirst().get("title"));assertEquals("이후 제목",visible.getLast().get("title"));
        assertEquals(List.of("2027-04-30","2027-05-31"),occurrences(owner,"2027-04-01","2027-06-01","UTC").stream().map(e->e.get("occurrence")).toList());assertEquals(4,rev(calendar.read(owner,id(original))));calendar.patch(owner,id(next),Map.of("revision",1,"scope","all","title","동일 시각 전체 이름","localStart","2027-01-31T09:00:00","localEnd","2027-01-31T10:00:00"));assertEquals("2027-02-28",calendar.read(owner,id(next)).get("firstOccurrence"));assertEquals(3,occurrences(owner,"2027-01-01","2027-04-01","UTC").size());
    }
    @Test void followingRangesCanSplitAgainAndDeleteWithoutRemovingEarlierPeriods(){
        String owner=account(),other=account(),page=page(owner);var input=event(page,"2027-01-01T10:00","2027-01-01T11:00");input.put("frequency","DAILY");input.put("count",5);var first=calendar.create(owner,input);
        status(404,()->calendar.patch(other,id(first),Map.of("revision",1,"scope","following","occurrence","2027-01-03","title","외부")));
        var second=calendar.patch(owner,id(first),Map.of("revision",1,"scope","following","occurrence","2027-01-03","title","중간"));var third=calendar.patch(owner,id(second),Map.of("revision",1,"scope","following","occurrence","2027-01-04","title","마지막"));assertEquals(2,third.get("count"));
        assertEquals(5,occurrences(owner,"2027-01-01","2027-01-08","UTC").size());status(409,()->calendar.patch(owner,id(first),Map.of("revision",1,"scope","following","occurrence","2027-01-02","title","오래된 변경")));
        calendar.delete(owner,id(third),Map.of("revision",1,"scope","following","occurrence","2027-01-04"));assertEquals(List.of("2027-01-01","2027-01-02","2027-01-03"),occurrences(owner,"2027-01-01","2027-01-08","UTC").stream().map(e->e.get("occurrence")).toList());
        var same=calendar.patch(owner,id(second),Map.of("revision",2,"scope","following","occurrence","2027-01-03","title","첫 발생 변경"));assertEquals(id(second),id(same));assertEquals(3,occurrences(owner,"2027-01-01","2027-01-08","UTC").size());
    }
    @Test void followingKeepsNominalLocalTimeAcrossDstAndRejectsIdentityCollisions(){
        String owner=account(),page=page(owner);var input=event(page,"2026-03-01T02:30","2026-03-01T03:30");input.put("timezone","America/New_York");input.put("frequency","DAILY");input.put("count",10);var first=calendar.create(owner,input);var used=calendar.create(owner,event(page,"2026-03-12T10:00","2026-03-12T11:00"));
        status(409,()->calendar.patch(owner,id(first),Map.of("revision",1,"scope","following","occurrence","2026-03-08","title","충돌","newId",id(used))));assertEquals(1,rev(calendar.read(owner,id(first))));
        var next=calendar.patch(owner,id(first),Map.of("revision",1,"scope","following","occurrence","2026-03-08","title","DST 이후","localStart","2026-03-08T02:30","localEnd","2026-03-08T03:30"));
        var visible=occurrences(owner,"2026-03-08","2026-03-11","America/New_York");assertEquals(3,visible.size());assertEquals("2026-03-08T03:30",visible.getFirst().get("localStart"));assertEquals("2026-03-09T02:30",visible.get(1).get("localStart"));assertEquals(3,next.get("count"));
    }
    @Test void followingInheritsDeliveredMarkersWithoutSendingOrCountingAnotherNotification(){
        String owner=account(),page=page(owner);var input=event(page,"2026-03-01T00:10","2026-03-01T01:10");input.put("frequency","DAILY");input.put("count",3);var original=calendar.create(owner,input);
        var job=reminders.jobs(owner).stream().filter(j->"2026-03-02".equals(j.get("occurrence"))).findFirst().orElseThrow();clock.advance(86400+360);delivery.deliver(owner,id(job));calendar.readNotification(owner,id(job));
        var next=calendar.patch(owner,id(original),Map.of("revision",1,"scope","following","occurrence","2026-03-02","title","이미 알린 이후","remindMinutes",0));var inherited=reminders.jobs(owner).stream().filter(j->id(next).equals(j.get("resource"))&&"2026-03-02".equals(j.get("occurrence"))).findFirst().orElseThrow();assertEquals("INHERITED",inherited.get("state"));clock.advance(600);delivery.deliver(owner,id(inherited));assertEquals(1,calendar.notifications(owner).size());assertEquals(1,reminders.jobs(owner).stream().filter(j->"DELIVERED".equals(j.get("state"))).count());
    }
    @Test void wholeTimezoneAndTimeEditsDoNotReopenThePrefixOfSplitRanges(){
        String owner=account(),page=page(owner);var input=event(page,"2027-01-01T09:00","2027-01-01T10:00");input.put("frequency","DAILY");input.put("count",5);var original=calendar.create(owner,input);
        var next=calendar.patch(owner,id(original),Map.of("revision",1,"scope","following","occurrence","2027-01-03","title","이후 구간"));
        var changed=calendar.patch(owner,id(next),Map.of("revision",1,"scope","all","timezone","Asia/Seoul"));assertEquals("2027-01-03",changed.get("firstOccurrence"));
        assertEquals(List.of("2027-01-01","2027-01-02","2027-01-03","2027-01-04","2027-01-05"),occurrences(owner,"2027-01-01","2027-01-08","UTC").stream().map(e->e.get("occurrence")).toList());
        changed=calendar.patch(owner,id(next),Map.of("revision",2,"scope","all","localStart","2027-01-01T11:00","localEnd","2027-01-01T12:00"));assertEquals("2027-01-03",changed.get("firstOccurrence"));assertEquals(3,changed.get("count"));assertEquals(2,rev(calendar.read(owner,id(original))));
        assertEquals("2027-01-03T11:00",occurrences(owner,"2027-01-03","2027-01-04","Asia/Seoul").getFirst().get("localStart"));
    }
    @Test void wholeRuleChangesStartAtTheCurrentSegmentAndKeepMonthEndForTimeOnlyChanges(){
        String owner=account(),page=page(owner);var input=event(page,"2027-01-31T09:00","2027-01-31T10:00");input.put("frequency","MONTHLY");input.put("count",5);var original=calendar.create(owner,input);
        var next=calendar.patch(owner,id(original),Map.of("revision",1,"scope","following","occurrence","2027-02-28","title","이후 월말"));
        var changed=calendar.patch(owner,id(next),Map.of("revision",1,"scope","all","timezone","Asia/Seoul","localStart","2027-01-31T11:00","localEnd","2027-01-31T12:00"));assertEquals("2027-02-28",changed.get("firstOccurrence"));
        assertEquals(List.of("2027-02-28","2027-03-31"),occurrences(owner,"2027-02-01","2027-04-01","UTC").stream().map(e->e.get("occurrence")).toList());
        changed=calendar.patch(owner,id(next),Map.of("revision",2,"scope","all","frequency","WEEKLY"));assertEquals("2027-02-28T11:00",changed.get("localStart"));assertEquals("2027-02-28",changed.get("firstOccurrence"));
        assertEquals(List.of("2027-02-28","2027-03-07","2027-03-14","2027-03-21"),occurrences(owner,"2027-02-01","2027-04-01","UTC").stream().map(e->e.get("occurrence")).toList());
    }
    @Test void wholeAllDayIntervalAndExplicitDateChangesRespectSegmentBounds(){
        String owner=account(),page=page(owner);var input=new LinkedHashMap<String,Object>(Map.of("page",page,"title","종일","timezone","UTC","allDay",true,"startDate","2027-01-01","endDate","2027-01-02","frequency","DAILY","until","2027-01-05"));var original=calendar.create(owner,input);
        var next=calendar.patch(owner,id(original),Map.of("revision",1,"scope","following","occurrence","2027-01-03","title","이후"));
        var changed=calendar.patch(owner,id(next),Map.of("revision",1,"scope","all","interval",2));assertEquals("2027-01-03",changed.get("firstOccurrence"));assertEquals("2027-01-03",changed.get("startDate"));
        assertEquals(List.of("2027-01-01","2027-01-02","2027-01-03","2027-01-05"),occurrences(owner,"2027-01-01","2027-01-08","UTC").stream().map(e->e.get("occurrence")).toList());
        changed=calendar.patch(owner,id(next),Map.of("revision",2,"scope","all","startDate","2027-01-04","endDate","2027-01-05"));assertEquals("2027-01-04",changed.get("firstOccurrence"));
        assertEquals(List.of("2027-01-01","2027-01-02","2027-01-04"),occurrences(owner,"2027-01-01","2027-01-08","UTC").stream().map(e->e.get("occurrence")).toList());
    }
    @Test void followingTimeAndEndOnlyChangesKeepMonthlyPhaseAcrossRepeatedSplits(){
        String owner=account(),page=page(owner);var input=event(page,"2027-01-31T09:00","2027-01-31T10:00");input.put("frequency","MONTHLY");input.put("count",5);var original=calendar.create(owner,input);
        var next=calendar.patch(owner,id(original),Map.of("revision",1,"scope","following","occurrence","2027-02-28","localStart","2027-02-28T11:00","localEnd","2027-02-28T12:00"));assertEquals("2027-01-31T11:00",next.get("localStart"));assertEquals("2027-02-28",next.get("firstOccurrence"));assertEquals(4,next.get("count"));
        next=calendar.patch(owner,id(next),Map.of("revision",1,"scope","following","occurrence","2027-02-28","localEnd","2027-02-28T13:00"));assertEquals("2027-01-31T13:00",next.get("localEnd"));
        var last=calendar.patch(owner,id(next),Map.of("revision",2,"scope","following","occurrence","2027-03-31","localStart","2027-03-31T14:00","localEnd","2027-03-31T15:00"));assertEquals(3,last.get("count"));
        assertEquals(List.of("2027-02-28","2027-03-31","2027-04-30"),occurrences(owner,"2027-02-01","2027-05-01","UTC").stream().map(e->e.get("occurrence")).toList());assertEquals("2027-05-31",occurrences(owner,"2027-05-01","2027-06-01","UTC").getFirst().get("occurrence"));assertEquals("2027-01-31T09:00",calendar.read(owner,id(original)).get("localStart"));
    }
    @Test void followingTimezoneAndAllDayDurationChangesKeepMonthlyUntilPhase(){
        String owner=account(),page=page(owner);var input=event(page,"2027-01-31T09:00","2027-01-31T10:00");input.put("frequency","MONTHLY");input.put("until","2027-05-31");var original=calendar.create(owner,input);
        var next=calendar.patch(owner,id(original),Map.of("revision",1,"scope","following","occurrence","2027-02-28","timezone","Asia/Seoul"));assertEquals("2027-01-31",next.get("startDate"));
        var all=calendar.patch(owner,id(next),Map.of("revision",1,"scope","following","occurrence","2027-03-31","allDay",true,"startDate","2027-03-31","endDate","2027-04-02"));assertEquals("2027-03-31",all.get("firstOccurrence"));assertEquals("2027-01-31",all.get("startDate"));assertEquals("2027-02-02",all.get("endDate"));assertEquals("2027-05-31",all.get("until"));
        var visible=occurrences(owner,"2027-03-01","2027-06-01","Asia/Seoul");assertEquals(List.of("2027-03-31","2027-04-30","2027-05-31"),visible.stream().map(e->e.get("occurrence")).toList());assertEquals("2027-05-02",visible.get(1).get("endDate"));assertEquals("2027-06-02",visible.get(2).get("endDate"));
    }
    @Test void followingDateAndRuleChangesStillRebaseExplicitly(){
        String owner=account(),page=page(owner);var input=event(page,"2027-01-31T09:00","2027-01-31T10:00");input.put("frequency","MONTHLY");input.put("count",4);var original=calendar.create(owner,input);
        var next=calendar.patch(owner,id(original),Map.of("revision",1,"scope","following","occurrence","2027-02-28","frequency","WEEKLY"));assertEquals("2027-02-28",next.get("startDate"));assertEquals(List.of("2027-02-28","2027-03-07","2027-03-14"),occurrences(owner,"2027-02-01","2027-04-01","UTC").stream().map(e->e.get("occurrence")).toList());
        var moved=calendar.patch(owner,id(next),Map.of("revision",1,"scope","following","occurrence","2027-03-07","localStart","2027-03-08T11:00","localEnd","2027-03-08T12:00"));assertEquals("2027-03-08",moved.get("firstOccurrence"));assertEquals(List.of("2027-02-28","2027-03-08","2027-03-15"),occurrences(owner,"2027-02-01","2027-04-01","UTC").stream().map(e->e.get("occurrence")).toList());
    }
    @Test void followingAllDayUntilBoundariesAndExplicitRebaseKeepPriorSegments(){
        String owner=account(),page=page(owner);var input=new LinkedHashMap<String,Object>(Map.of("page",page,"title","종일 격주","timezone","Asia/Seoul","allDay",true,"startDate","2027-01-01","endDate","2027-01-02","frequency","WEEKLY","interval",2,"until","2027-02-12","remindMinutes",-1));var first=calendar.create(owner,input);
        var next=calendar.patch(owner,id(first),Map.of("revision",1,"scope","following","occurrence","2027-01-15","title","이후 종일"));assertEquals("2027-01-14",calendar.read(owner,id(first)).get("until"));assertEquals("2027-02-12",next.get("until"));assertEquals(0,next.get("count"));
        assertEquals(List.of("2027-01-01","2027-01-15","2027-01-29","2027-02-12"),occurrences(owner,"2027-01-01","2027-02-15","Asia/Seoul").stream().map(e->e.get("occurrence")).toList());
        status(400,()->calendar.patch(owner,id(next),Map.of("revision",1,"scope","following","occurrence","2027-01-29","until","2027-01-28")));assertEquals(1,rev(calendar.read(owner,id(next))));
        var rebased=calendar.patch(owner,id(next),Map.of("revision",1,"scope","following","occurrence","2027-01-29","startDate","2027-01-30","endDate","2027-01-31"));assertEquals("2027-01-30",rebased.get("firstOccurrence"));assertEquals(List.of("2027-01-01","2027-01-15","2027-01-30"),occurrences(owner,"2027-01-01","2027-02-15","Asia/Seoul").stream().map(e->e.get("occurrence")).toList());
        calendar.delete(owner,id(rebased),Map.of("revision",1,"scope","following","occurrence","2027-01-30"));assertEquals(2,occurrences(owner,"2027-01-01","2027-02-15","Asia/Seoul").size());
    }

}
