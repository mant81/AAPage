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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:shares;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.reminders.enabled=false","dimpage.retention.enabled=false"})
@Import(AdminDomainTest.TimeConfiguration.class)
class ShareTest {
 @Autowired ShareService service;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired PageService pages;@Autowired JdbcTemplate db;@Autowired AdminDomainTest.MutableClock clock;final ObjectMapper json=new ObjectMapper();
 @BeforeEach void reset(){clock.now.set(Instant.parse("2026-11-30T00:00:00Z"));}
 String owner(){String id=UUID.randomUUID().toString();users.insertUser(Map.of("id",id,"email",id+"@example.test","name","공유 검증","passwordHash","fixture-unused"));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(id);return id;}
 String invite(String owner,String page,String member){return ((Map<?,?>)service.invite(owner,page,member+"@example.test")).get("id").toString();}
 void status(int expected,Runnable action){assertEquals(expected,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
 @Test void invitationsRequireAcceptanceAndCannotRevealPrivateMetadataOrOtherPages(){
  String owner=owner(),member=owner(),other=owner(),secret=UUID.randomUUID().toString();var page=pages.create(owner,Map.of("space","s","title","공유 대상","body","공개 내용","vaultRefs",List.of(secret)));var child=pages.create(owner,Map.of("space","s","parent",page.get("id"),"title","비공유 자식"));String id=invite(owner,page.get("id").toString(),member);
  assertFalse(json.writeValueAsString(service.received(member)).contains("공유 대상"));status(404,()->service.read(member,id));status(404,()->service.accept(other,id));service.accept(member,id);String output=json.writeValueAsString(service.read(member,id));assertTrue(output.contains("공유 대상"));for(String key:List.of(secret,"vaultRefs","space","parent","비공유 자식"))assertFalse(output.contains(key));status(404,()->pages.read(member,page.get("id").toString()));status(404,()->pages.read(member,child.get("id").toString()));status(404,()->service.read(other,id));status(400,()->service.edit(member,id,Map.of("revision",1,"vaultRefs",List.of())));
 }
 @Test void concurrentEditsRespectCasAndPreserveVaultReferencesAndHistory()throws Exception{
  String owner=owner(),member=owner(),ref=UUID.randomUUID().toString();var page=pages.create(owner,Map.of("space","s","title","공유 대상","vaultRefs",List.of(ref)));String id=invite(owner,page.get("id").toString(),member);service.accept(member,id);
  try(var pool=Executors.newFixedThreadPool(2)){var start=new CountDownLatch(1);Callable<Integer> edit=()->{start.await();try{service.edit(member,id,Map.of("revision",1,"title","동시 변경"));return 200;}catch(ResponseStatusException e){return e.getStatusCode().value();}};var a=pool.submit(edit);var b=pool.submit(edit);start.countDown();assertEquals(Set.of(200,409),Set.of(a.get(),b.get()));}
  assertEquals(2,pages.revisions(owner,page.get("id").toString()).size());assertEquals(List.of(ref),pages.read(owner,page.get("id").toString()).get("vaultRefs"));service.revoke(owner,id);status(404,()->service.edit(member,id,Map.of("revision",2,"title","철회 후")));assertEquals("동시 변경",pages.read(owner,page.get("id").toString()).get("title"));
 }
 @Test void expiredSuspendedDeletedAndTrashedPagesCannotRemainShared(){
  String owner=owner(),member=owner();var page=pages.create(owner,Map.of("space","s","title","기한"));String pageId=page.get("id").toString(),id=invite(owner,pageId,member);clock.advance(7*86400);final String expired=id;status(410,()->service.accept(member,expired));assertEquals(0,service.received(member).size());id=invite(owner,pageId,member);service.accept(member,id);final String current=id;
  db.update("UPDATE dim_users SET status='SUSPENDED' WHERE id=?",owner);status(404,()->service.read(member,current));assertEquals(0,service.received(member).size());db.update("UPDATE dim_users SET status='ACTIVE' WHERE id=?",owner);
  var trash=pages.deletePage(owner,pageId,Map.of("revision",1));status(404,()->service.read(member,current));pages.restoreTrash(owner,trash.get("id").toString());assertEquals(0,service.received(member).size());assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_page_shares WHERE id=?",Integer.class,current));
 }
 @Test void recipientCanLeaveButCannotInviteOthersOrModifyOwnerState(){String owner=owner(),member=owner(),other=owner();var page=pages.create(owner,Map.of("space","s","title","선택 페이지"));String id=invite(owner,page.get("id").toString(),member);service.accept(member,id);status(404,()->service.invite(member,page.get("id").toString(),other+"@example.test"));status(404,()->service.revoke(other,id));service.revoke(member,id);status(404,()->service.read(member,id));status(400,()->service.invite(owner,page.get("id").toString(),owner+"@example.test"));}
}
