package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:retention;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.retention.enabled=false","dimpage.reminders.enabled=false"})
@Import(AdminDomainTest.TimeConfiguration.class)
class RetentionTest {
 @Autowired TemplateService templates; @Autowired AttachmentService attachments; @Autowired ShareService shares; @Autowired RetentionService service; @Autowired WorkspaceMapper users; @Autowired AuthMapper auth; @Autowired PageService pages; @Autowired JdbcTemplate db; @Autowired PasswordEncoder encoder; @Autowired AdminDomainTest.MutableClock clock;
 final String password="Retention-fixture-password-2026";
 @BeforeEach void reset(){clock.now.set(Instant.parse("2026-11-30T00:00:00Z"));}
 AccountPrincipal account(){String id=UUID.randomUUID().toString(),email=id+"@example.test";users.insertUser(Map.of("id",id,"email",email,"name","삭제 검증","passwordHash",encoder.encode(password)));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(id);return new AccountPrincipal(users.findUser(email));}
 Map<String,String> body(){return Map.of("password",password,"confirmation","탈퇴");}
 void status(int code,Runnable action){assertEquals(code,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
 int count(String table,String owner){return db.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE owner_id=?",Integer.class,owner);}
 @Test void requiresPasswordConfirmationCurrentSessionAndProtectsOperators(){
  var p=account();status(403,()->service.request(p,Map.of("password","wrong","confirmation","탈퇴")));status(400,()->service.request(p,Map.of("password",password,"confirmation","DELETE")));assertEquals("ACTIVE",users.findUser(p.getUsername()).get("status"));
  auth.revokeSessions(p.ownerId());status(401,()->service.request(p,body()));var op=account();db.update("INSERT INTO dim_admin_roles(owner_id,created_ms) VALUES(?,0)",op.ownerId());status(409,()->service.request(op,body()));assertEquals(0,count("dim_deletion_ledger",op.ownerId()));
 }
 @Test void immediatelyRevokesAccessAndPurgesEntireTreeAfterExactlySevenDays(){
  var p=account();var other=account();String owner=p.ownerId();var parent=pages.create(owner,Map.of("space","s","title","개인 비밀"));pages.create(owner,Map.of("space","s","parent",parent.get("id"),"title","자식"));pages.read(owner,parent.get("id").toString());pages.create(other.ownerId(),Map.of("space","s","title","보존할 다른 회원"));
  templates.save(owner,"retained-template",Map.of("name","삭제할 사본","page",parent.get("id")));
  attachments.upload(owner,parent.get("id").toString(),"retained-file",Map.of("envelope",new AttachmentTest().envelope()));
  shares.invite(owner,parent.get("id").toString(),other.getUsername());
  db.update("INSERT INTO dim_member_mfa(owner_id,enabled,secret_cipher) VALUES(?,TRUE,'fixture-unused')",owner);
  db.update("INSERT INTO dim_member_recovery(owner_id,code_hash) VALUES(?,?)",owner,"b".repeat(64));
  db.update("INSERT INTO dim_auth_devices(owner_id,device_hash) VALUES(?,?)",owner,"a".repeat(64));
  long before=clock.millis();var receipt=service.request(p,body());assertEquals(before+7*RetentionService.DAY,receipt.get("deleteAfter"));assertEquals("DELETION_PENDING",users.findUser(p.getUsername()).get("status"));assertEquals("REVOKED",users.findUser(p.getUsername()).get("passwordHash"));status(401,()->service.request(p,body()));
  clock.advance(7*86400-1);assertEquals(0,service.purgeDue());assertEquals(2,count("dim_pages",owner));clock.advance(1);assertEquals(1,service.purgeDue());assertNull(users.findUser(p.getUsername()));
  for(String table:List.of("dim_member_recovery","dim_member_mfa","dim_attachments","dim_templates","dim_page_shares","dim_workspaces","dim_spaces","dim_pages","dim_page_revisions","dim_page_tags","dim_page_visits","dim_notifications","dim_reminders","dim_data_transfers","dim_auth_tokens","dim_auth_devices","dim_audit"))assertEquals(0,count(table,owner),table);
  assertNotNull(users.findUser(other.getUsername()));assertEquals(1,count("dim_pages",other.ownerId()));assertEquals(1,count("dim_deletion_ledger",owner));assertEquals(0,service.purgeDue());
  clock.advance(35*86400);service.purgeDue();assertEquals(0,count("dim_deletion_ledger",owner));
 }
 @Test void constraintFailureRollsBackAllDeletionsThenAllowsRetry(){
  var p=account();pages.create(p.ownerId(),Map.of("space","s","title","트랜잭션 보존"));service.request(p,body());clock.advance(7*86400);
  String table="fixture_retention_"+UUID.randomUUID().toString().replace("-","");db.execute("CREATE TABLE "+table+" (owner_id VARCHAR(36) REFERENCES dim_users(id))");
  try{db.update("INSERT INTO "+table+" VALUES(?)",p.ownerId());assertThrows(RuntimeException.class,service::purgeDue);assertEquals(1,count("dim_pages",p.ownerId()));assertEquals(1,count("dim_workspaces",p.ownerId()));assertNull(db.queryForObject("SELECT purged_ms FROM dim_deletion_ledger WHERE owner_id=?",Long.class,p.ownerId()));}
  finally{db.execute("DROP TABLE "+table);}assertEquals(1,service.purgeDue());
 }
 @Test void restoredPendingMemberCannotRegainAccessDuringTheSevenDayWindow(){
  var p=account();service.request(p,body());db.update("UPDATE dim_users SET status='ACTIVE',password_hash=? WHERE id=?",encoder.encode(password),p.ownerId());long version=((Number)users.findUser(p.getUsername()).get("sessionVersion")).longValue();assertEquals(1,service.reapply());assertEquals("DELETION_PENDING",users.findUser(p.getUsername()).get("status"));assertEquals(version+1,users.findUser(p.getUsername()).get("sessionVersion"));assertEquals(1,count("dim_workspaces",p.ownerId()));assertEquals(0,service.purgeDue());clock.advance(7*86400);service.purgeDue();
 }
 @Test void currentLedgerRemovesAResurrectedMemberBeforeRestoredTraffic(){
  var p=account();service.request(p,body());clock.advance(7*86400);service.purgeDue();
  users.insertUser(Map.of("id",p.ownerId(),"email",p.getUsername(),"name","복원된 옛 사본","passwordHash",encoder.encode(password)));users.createWorkspace(p.ownerId(),"{}");assertNotNull(users.findUser(p.getUsername()));assertEquals(1,service.reapply());assertNull(users.findUser(p.getUsername()));assertEquals(1,count("dim_deletion_ledger",p.ownerId()));
 }
}
