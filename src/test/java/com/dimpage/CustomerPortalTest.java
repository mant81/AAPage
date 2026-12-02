package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:customer-portals;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.scheduling.enabled=false"})
@Import(AdminDomainTest.TimeConfiguration.class)
class CustomerPortalTest {
 @Autowired CustomerPortalService service;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired JdbcTemplate db;@Autowired RetentionService retention;@Autowired AdminDomainTest.MutableClock clock;
 @BeforeEach void reset(){clock.now.set(Instant.parse("2026-12-02T00:00:00Z"));}
 String account(){String id=UUID.randomUUID().toString();users.insertUser(Map.of("id",id,"email",id+"@example.test","name","고객 포털 검증","passwordHash","fixture-unused"));users.createWorkspace(id,"{\"projects\":[{\"id\":\"A\",\"name\":\"프로젝트 A\"},{\"id\":\"B\",\"name\":\"프로젝트 B\"}],\"spaces\":[],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(id);return id;}
 @SuppressWarnings("unchecked") Map<String,Object> object(Object value){return (Map<String,Object>)value;}
 String portal(String owner,String project){return object(service.create(owner,Map.of("projectId",project))).get("id").toString();}
 String invite(String owner,String portal,String member){return object(service.invite(owner,portal,Map.of("email",member+"@example.test"))).get("id").toString();}
 Map<String,Object> submit(String actor,String portal,String title){return object(service.submit(actor,portal,Map.of("title",title,"details","<script>not executable</script> 한글 상세","kind","BUG")));}
 void status(int code,Runnable work){assertEquals(code,assertThrows(ResponseStatusException.class,work::run).getStatusCode().value());}
 @Test void acceptedCustomersAreConfinedToTheirOwnProjectAndPrivateDataIsAbsent(){
  String owner=account(),a=account(),b=account(),stranger=account(),pa=portal(owner,"A"),pb=portal(owner,"B");invite(owner,pa,a);invite(owner,pb,b);
  status(404,()->service.read(a,pa));status(404,()->service.accept(stranger,pa));service.accept(a,pa);service.accept(b,pb);
  var qa=submit(a,pa,"A 전용 QA");var qb=submit(b,pb,"B 전용 QA");assertEquals("QA-000001",qa.get("number"));assertEquals("QA-000001",qb.get("number"));
  for(String denied:List.of(b,stranger)){status(404,()->service.read(denied,pa));status(404,()->service.qas(denied,pa,"","",0));status(404,()->service.qa(denied,pa,qa.get("id").toString()));status(404,()->submit(denied,pa,"위조"));}
  status(404,()->service.qa(b,pb,qa.get("id").toString()));status(404,()->service.members(a,pa));status(404,()->service.invite(a,pa,Map.of("email",b+"@example.test")));
  assertFalse(service.read(a,pa).toString().contains(owner));assertFalse(service.qas(a,pa,"","",0).toString().contains("B 전용 QA"));assertFalse(service.qa(a,pa,qa.get("id").toString()).containsKey("reporter_id"));
  assertEquals(pa,portal(owner,"A"));status(400,()->service.submit(a,pa,Map.of("title","위조","details","내용","kind","BUG","owner_id",owner)));
 }
 @Test void revocationExpiryAndOwnerOrMemberSuspensionTakeEffectImmediately(){
  String owner=account(),a=account(),p=portal(owner,"A"),grant=invite(owner,p,a);service.accept(a,p);var qa=submit(a,p,"보존 QA");service.revoke(owner,p,grant);status(404,()->service.qa(a,p,qa.get("id").toString()));
  invite(owner,p,a);clock.advance(7*86400);status(404,()->service.accept(a,p));assertEquals(0,((List<?>)service.list(a)).size());invite(owner,p,a);service.accept(a,p);
  db.update("UPDATE dim_users SET status='SUSPENDED' WHERE id=?",a);status(404,()->service.read(a,p));db.update("UPDATE dim_users SET status='ACTIVE' WHERE id=?",a);
  db.update("UPDATE dim_users SET status='DELETION_PENDING' WHERE id=?",owner);status(404,()->service.read(a,p));assertEquals(0,((List<?>)service.list(a)).size());
 }
 @Test void concurrentReceiptsAreUniqueAndStatusUpdatesUseCas()throws Exception{
  String owner=account(),a=account(),p=portal(owner,"A");invite(owner,p,a);service.accept(a,p);
  var numbers=new HashSet<>();try(var pool=Executors.newFixedThreadPool(4)){var pending=new ArrayList<Future<Map<String,Object>>>();for(int i=0;i<12;i++)pending.add(pool.submit(()->submit(a,p,"동시 접수")));for(var result:pending)assertTrue(numbers.add(result.get().get("number")));}
  assertEquals(12,numbers.size());var qa=submit(a,p,"상태 충돌");String id=qa.get("id").toString();status(404,()->service.update(a,p,id,Map.of("revision",1,"status","COMPLETED")));
  service.update(owner,p,id,Map.of("revision",1,"status","IN_PROGRESS"));status(409,()->service.update(owner,p,id,Map.of("revision",1,"status","COMPLETED")));assertEquals("IN_PROGRESS",service.qa(a,p,id).get("status"));
 }
 @Test void paginationSearchAndInputBoundsDoNotCrossProject(){
  String owner=account(),a=account(),p=portal(owner,"A"),other=portal(owner,"B");invite(owner,p,a);service.accept(a,p);
  for(int i=0;i<53;i++)submit(a,p,"검색%_"+i);submit(owner,other,"검색%_외부");
  var first=object(service.qas(a,p,"%_","",0));assertEquals(50,((List<?>)first.get("items")).size());var next=object(service.qas(a,p,"%_","",((Number)first.get("next")).longValue()));assertEquals(3,((List<?>)next.get("items")).size());
  assertEquals(1,((List<?>)object(service.qas(a,p,"QA-000001","",0)).get("items")).size());status(400,()->service.qas(a,p,"","INVALID",0));status(400,()->service.qas(a,p,"","",-1));status(400,()->submit(a,p,"x".repeat(201)));
 }
 @Test void deletionLedgerPurgesReporterQasAndOwnedPortalsWithoutAffectingOthers(){
  String owner=account(),a=account(),b=account(),p=portal(owner,"A");invite(owner,p,a);invite(owner,p,b);service.accept(a,p);service.accept(b,p);String removed=submit(a,p,"삭제 대상").get("id").toString(),kept=submit(b,p,"보존 대상").get("id").toString();
  db.update("INSERT INTO dim_deletion_ledger(owner_id,requested_ms,due_ms) VALUES(?,?,?)",a,clock.millis()-8*RetentionService.DAY,clock.millis()-RetentionService.DAY);retention.reapply();assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_portal_qas WHERE id=?",Integer.class,removed));assertEquals("보존 대상",service.qa(b,p,kept).get("title"));
  db.update("INSERT INTO dim_deletion_ledger(owner_id,requested_ms,due_ms) VALUES(?,?,?)",owner,clock.millis()-8*RetentionService.DAY,clock.millis()-RetentionService.DAY);retention.reapply();assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_customer_portals WHERE id=?",Integer.class,p));assertNotNull(users.findUser(b+"@example.test"));
 }
 @Test void bulkInvitationSupportsUnregisteredPersonalAccountsWithoutBypassingVerification(){
  String owner=account(),a=account(),p=portal(owner,"A"),future=UUID.randomUUID().toString(),email=future+"@example.test";
  var batch=object(service.bulkInvite(owner,p,Map.of("emails",List.of(a+"@example.test",email,(a+"@example.test").toUpperCase(Locale.ROOT)))));assertEquals(2,batch.get("invited"));assertEquals(1,batch.get("duplicates"));assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_users WHERE email=?",Integer.class,email));
  String invitation=db.queryForObject("SELECT id FROM dim_portal_email_invites WHERE portal_id=? AND email=?",String.class,p,email);
  users.insertUser(Map.of("id",future,"email",email,"name","새 고객","passwordHash","fixture-unused"));users.createWorkspace(future,"{\"projects\":[],\"spaces\":[],\"pages\":[]}");status(404,()->service.accept(future,p));auth.verify(future);
  assertTrue(service.list(future).toString().contains(p));service.accept(future,p);service.accept(future,p);assertEquals(invitation,db.queryForObject("SELECT id FROM dim_portal_members WHERE portal_id=? AND member_id=?",String.class,p,future));assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_portal_email_invites WHERE portal_id=? AND email=?",Integer.class,p,email));
  service.revoke(owner,p,invitation);status(404,()->service.read(future,p));status(400,()->service.bulkInvite(owner,p,Map.of("emails",Collections.nCopies(51,email))));
  int count=db.queryForObject("SELECT COUNT(*) FROM dim_portal_email_invites WHERE portal_id=?",Integer.class,p);status(400,()->service.bulkInvite(owner,p,Map.of("emails",List.of("new-unregistered@example.test","invalid-email"))));assertEquals(count,db.queryForObject("SELECT COUNT(*) FROM dim_portal_email_invites WHERE portal_id=?",Integer.class,p));status(400,()->service.bulkInvite(owner,p,Map.of("emails",List.of("partial-must-rollback@example.test",owner+"@example.test"))));assertEquals(count,db.queryForObject("SELECT COUNT(*) FROM dim_portal_email_invites WHERE portal_id=?",Integer.class,p));
 }
 @Test void requesterIdentityAndStatisticsAreOwnerOnlyAndNamesDoNotMergeAccounts(){
  String owner=account(),a=account(),b=account(),p=portal(owner,"A"),other=portal(owner,"B");invite(owner,p,a);invite(owner,p,b);service.accept(a,p);service.accept(b,p);
  var first=submit(a,p,"첫 요청");submit(a,p,"둘째 요청");submit(b,p,"다른 요청자");submit(owner,other,"다른 프로젝트 제외");service.update(owner,p,first.get("id").toString(),Map.of("status","COMPLETED","revision",1));
  assertEquals(a+"@example.test",((Map<?,?>)service.qa(owner,p,first.get("id").toString()).get("requester")).get("email"));assertFalse(service.qa(a,p,first.get("id").toString()).containsKey("requester"));
  var report=object(service.stats(owner,p,"2026-12-02","2026-12-02"));assertEquals(3,report.get("total"));assertEquals(2,((List<?>)report.get("requesters")).size());assertEquals(1L,((Map<?,?>)report.get("byStatus")).get("COMPLETED"));assertEquals(3L,((Map<?,?>)report.get("days")).get("2026-12-02"));
  assertEquals(2,((List<?>)object(service.qas(owner,p,"","",0,a)).get("items")).size());status(404,()->service.stats(a,p,"",""));status(404,()->service.qas(a,p,"","",0,b));status(400,()->service.submit(a,p,Map.of("title","위조 요청자","details","내용","kind","BUG","reporter_id",b)));
 }
 @Test void reportingDatesUseKoreanDayBoundariesAndPendingEmailInvitesExpire(){
  String owner=account(),a=account(),p=portal(owner,"A");invite(owner,p,a);service.accept(a,p);
  clock.now.set(Instant.parse("2026-12-01T14:59:59Z"));submit(a,p,"한국 12월 1일");clock.advance(1);submit(a,p,"한국 12월 2일");
  assertEquals(1,object(service.stats(owner,p,"2026-12-01","2026-12-01")).get("total"));assertEquals(1,object(service.stats(owner,p,"2026-12-02","2026-12-02")).get("total"));status(400,()->service.stats(owner,p,"2026-12-02","2026-12-01"));status(400,()->service.stats(owner,p,"2020-01-01","2026-12-01"));
  String future=UUID.randomUUID().toString();service.invite(owner,p,Map.of("email",future+"@example.test"));clock.advance(7*86400);users.insertUser(Map.of("id",future,"email",future+"@example.test","name","기한 지난 고객","passwordHash","fixture-unused"));users.createWorkspace(future,"{}");auth.verify(future);status(404,()->service.accept(future,p));assertTrue(((List<?>)service.list(future)).isEmpty());retention.purgeDue();assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_portal_email_invites WHERE portal_id=?",Integer.class,p));
 }

}
