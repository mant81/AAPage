package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={"spring.datasource.url=jdbc:h2:mem:backup-domain;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.scheduling.enabled=false","dimpage.reminders.enabled=false","dimpage.retention.enabled=false","dimpage.push.enabled=false"})
@Import(AdminDomainTest.TimeConfiguration.class)
class BackupServiceTest {
    @TempDir Path directory;
    @Autowired BackupService service;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired PageService pages;@Autowired RetentionService retention;@Autowired JdbcTemplate db;@Autowired PasswordEncoder encoder;@Autowired DataSource dataSource;@Autowired AdminDomainTest.MutableClock clock;
    BackupStore store,journal;Path key;
    final String password="Backup-fixture-password-2026";
    @BeforeEach void initialize()throws Exception {
        // This class owns this isolated database; clear only its synthetic fixtures.
        db.update("UPDATE dim_pages SET parent_id=NULL");for(String table:BackupCodec.TABLES.reversed())db.update("DELETE FROM "+table);
        clock.now.set(Instant.parse("2026-11-30T00:00:00Z"));key=directory.resolve("key");BackupStore.createKey(key);BackupStore.initialize(directory.resolve("store"));BackupStore.initialize(directory.resolve("journal"));store=new BackupStore(directory.resolve("store"),key,clock);journal=new BackupStore(directory.resolve("journal"),key,clock);
    }
    AccountPrincipal account(){String id=UUID.randomUUID().toString(),email=id+"@example.test";users.insertUser(Map.of("id",id,"email",email,"name","백업 검증","passwordHash",encoder.encode(password)));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(id);return new AccountPrincipal(users.findUser(email));}
    DataSource targetDataSource(){return new DriverManagerDataSource("jdbc:h2:mem:restore-"+UUID.randomUUID()+";MODE=MariaDB;DB_CLOSE_DELAY=-1","sa","");}
    record Target(JdbcTemplate db,BackupService service){}
    Target target(){var source=targetDataSource();var flyway=Flyway.configure().dataSource(source).baselineVersion("0").cleanDisabled(true).load();DatabaseMigration.migrate(flyway);var jdbc=new JdbcTemplate(source);var manager=new DataSourceTransactionManager(source);return new Target(jdbc,new BackupService(source,flyway,jdbc,new RetentionService(jdbc,clock,null,null,manager),clock,manager));}
    @Test void restoresTreesHistoryAttachmentsAndSecurityStateThenReappliesFreshPendingLedger()throws Exception {
        var deleted=account();var retained=account();var root=pages.create(retained.ownerId(),Map.of("space","s","title","보존할 한글 원본","body","private original content"));var child=pages.create(retained.ownerId(),Map.of("space","s","parent",root.get("id"),"title","하위 페이지"));pages.create(deleted.ownerId(),Map.of("space","s","title","삭제 대기 원본"));
        db.update("INSERT INTO dim_admin_roles(owner_id,created_ms) VALUES(?,0)",retained.ownerId());
        db.update("INSERT INTO dim_attachments(owner_id,id,page_id,label,envelope,digest,byte_size,created_ms) VALUES(?,'file',?,'encrypted','opaque-fixture',?,14,0)",retained.ownerId(),root.get("id"),"a".repeat(64));
        db.update("INSERT INTO dim_auth_devices(owner_id,device_hash) VALUES(?,?)",retained.ownerId(),"b".repeat(64));
        var backup=service.backup(store,false);retention.request(deleted,Map.of("password",password,"confirmation","탈퇴"));clock.advance(3*86400);var ledger=service.backup(journal,true);var target=target();var receipt=target.service.restore(store,backup.id(),journal,ledger.id());
        assertEquals("ISOLATED_RESTORED",receipt.status());assertEquals("DELETION_PENDING",target.db.queryForObject("SELECT status FROM dim_users WHERE id=?",String.class,deleted.ownerId()));assertEquals(3,target.db.queryForObject("SELECT COUNT(*) FROM dim_pages",Integer.class));
        assertEquals(root.get("id"),target.db.queryForObject("SELECT parent_id FROM dim_pages WHERE owner_id=? AND id=?",String.class,retained.ownerId(),child.get("id")));assertEquals("private original content",target.db.queryForObject("SELECT body FROM dim_pages WHERE owner_id=? AND id=?",String.class,retained.ownerId(),root.get("id")));assertEquals("opaque-fixture",target.db.queryForObject("SELECT envelope FROM dim_attachments WHERE owner_id=?",String.class,retained.ownerId()));
        assertEquals("RECOVERY_RESET_REQUIRED",target.db.queryForObject("SELECT password_hash FROM dim_users WHERE id=?",String.class,retained.ownerId()));assertFalse(target.db.queryForObject("SELECT enabled FROM dim_admin_roles WHERE owner_id=?",Boolean.class,retained.ownerId()));assertEquals(0,target.db.queryForObject("SELECT COUNT(*) FROM dim_auth_devices",Integer.class));assertEquals(0,target.db.queryForObject("SELECT COUNT(*) FROM dim_auth_tokens",Integer.class));
        assertEquals("ACTIVE",users.findUser(retained.getUsername()).get("status"));assertTrue(encoder.matches(password,users.findUser(retained.getUsername()).get("passwordHash").toString()));
    }
    @Test void expiredDeletionIsNotResurrectedFromOlderBackup()throws Exception {
        var deleted=account();var retained=account();pages.create(deleted.ownerId(),Map.of("space","s","title","삭제할 데이터"));var kept=pages.create(retained.ownerId(),Map.of("space","s","title","다른 회원 데이터"));var backup=service.backup(store,false);retention.request(deleted,Map.of("password",password,"confirmation","탈퇴"));clock.advance(7*86400);retention.purgeDue();var ledger=service.backup(journal,true);var target=target();target.service.restore(store,backup.id(),journal,ledger.id());assertEquals(0,target.db.queryForObject("SELECT COUNT(*) FROM dim_users WHERE id=?",Integer.class,deleted.ownerId()));assertEquals(0,target.db.queryForObject("SELECT COUNT(*) FROM dim_pages WHERE owner_id=?",Integer.class,deleted.ownerId()));assertEquals(kept.get("id"),target.db.queryForObject("SELECT id FROM dim_pages WHERE owner_id=?",String.class,retained.ownerId()));assertEquals(1,target.db.queryForObject("SELECT COUNT(*) FROM dim_deletion_ledger WHERE owner_id=?",Integer.class,deleted.ownerId()));
    }
    @Test void rejectsExistingTargetAndStaleLedgerWithoutChangingEitherDatabase()throws Exception {
        var account=account();pages.create(account.ownerId(),Map.of("space","s","title","원본"));var backup=service.backup(store,false);var ledger=service.backup(journal,true);var collocated=service.backup(store,true);var isolated=target();assertThrows(BackupStore.Failure.class,()->isolated.service.restore(store,backup.id(),store,collocated.id()));assertEquals(0,isolated.db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));var target=target();target.db.update("INSERT INTO dim_users(id,email,display_name,password_hash) VALUES('existing','existing@example.test','unique existing target','fixture')");assertThrows(BackupStore.Failure.class,()->target.service.restore(store,backup.id(),journal,ledger.id()));assertEquals(1,target.db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));assertEquals("unique existing target",target.db.queryForObject("SELECT display_name FROM dim_users",String.class));
        clock.advance(301);var empty=target();assertThrows(BackupStore.Failure.class,()->empty.service.restore(store,backup.id(),journal,ledger.id()));assertEquals(0,empty.db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));
    }
    @Test void malformedAuthenticatedPayloadRollsBackAlreadyImportedRows()throws Exception {
        var account=account();pages.create(account.ownerId(),Map.of("space","s","title","롤백 검증"));var malformed=store.write("14","FULL",out->{try(var connection=dataSource.getConnection()){BackupCodec.write(connection,BackupCodec.TABLES,out);out.writeByte(99);}});var ledger=service.backup(journal,true);var target=target();assertThrows(BackupStore.Failure.class,()->target.service.restore(store,malformed.id(),journal,ledger.id()));for(String table:BackupCodec.TABLES)assertEquals(0,target.db.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class),table);assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM dim_pages",Integer.class));
    }
    @Test void refusesUncoveredApplicationTableInsteadOfSilentlyOmittingIt()throws Exception {
        db.execute("CREATE TABLE dim_future_fixture(id INTEGER)");try{assertThrows(BackupStore.Failure.class,()->service.backup(store,false));}finally{db.execute("DROP TABLE dim_future_fixture");}try(var files=Files.list(directory.resolve("store"))){assertEquals(0,files.filter(p->p.toString().endsWith(".dimbak")).count());}
    }
    @Test void singleMemberRestoreExcludesOtherMembersSharesAndPreservesTree()throws Exception {
        var selected=account();var other=account();var rootPage=pages.create(selected.ownerId(),Map.of("space","s","title","selected private root"));var child=pages.create(selected.ownerId(),Map.of("space","s","parent",rootPage.get("id"),"title","selected child"));pages.create(other.ownerId(),Map.of("space","s","title","FOREIGN-MEMBER-DATA"));
        db.update("INSERT INTO dim_page_shares(id,owner_id,page_id,member_id,state,created_ms,expires_ms) VALUES(?,?,?,?,?,?,?)",UUID.randomUUID().toString(),selected.ownerId(),rootPage.get("id"),other.ownerId(),"PENDING",clock.millis(),clock.millis()+86400000);
        var full=service.backup(store,false);var ledger=service.backup(journal,true);var target=target();var receipt=target.service.restoreMember(store,full.id(),journal,ledger.id(),selected.ownerId());
        assertEquals("ISOLATED_MEMBER_RESTORED",receipt.status());assertEquals(1,target.db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));assertEquals(2,target.db.queryForObject("SELECT COUNT(*) FROM dim_pages",Integer.class));assertEquals(0,target.db.queryForObject("SELECT COUNT(*) FROM dim_page_shares",Integer.class));
        assertEquals(rootPage.get("id"),target.db.queryForObject("SELECT parent_id FROM dim_pages WHERE id=?",String.class,child.get("id")));assertEquals("RECOVERY_RESET_REQUIRED",target.db.queryForObject("SELECT password_hash FROM dim_users",String.class));
        var missing=target();assertThrows(BackupStore.Failure.class,()->missing.service.restoreMember(store,full.id(),journal,ledger.id(),UUID.randomUUID().toString()));assertEquals(0,missing.db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));
    }
    @Test void singleMemberRestoreHonorsLatestDeletionWithoutImportingForeignLedger()throws Exception {
        var selected=account();var other=account();pages.create(selected.ownerId(),Map.of("space","s","title","selected"));var full=service.backup(store,false);retention.request(selected,Map.of("password",password,"confirmation","탈퇴"));retention.request(other,Map.of("password",password,"confirmation","탈퇴"));clock.advance(7*86400);retention.purgeDue();var latest=service.backup(journal,true);var target=target();target.service.restoreMember(store,full.id(),journal,latest.id(),selected.ownerId());
        assertEquals(0,target.db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));assertEquals(1,target.db.queryForObject("SELECT COUNT(*) FROM dim_deletion_ledger",Integer.class));assertEquals(selected.ownerId(),target.db.queryForObject("SELECT owner_id FROM dim_deletion_ledger",String.class));
    }
    @Test void snapshotsRemainTransactionallyConsistentWhileAcknowledgedPagesAreChanging()throws Exception {
        var selected=account();var other=account();var page=pages.create(selected.ownerId(),Map.of("space","s","title","concurrent snapshot","body","initial"));pages.create(other.ownerId(),Map.of("space","s","title","foreign snapshot data"));String id=page.get("id").toString();
        var running=new java.util.concurrent.atomic.AtomicBoolean(true);var entered=new java.util.concurrent.CountDownLatch(1);var versions=new HashSet<Long>();
        try(var pool=java.util.concurrent.Executors.newSingleThreadExecutor()){
            var writer=pool.submit(()->{try{long version=1;entered.countDown();long until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(30);while(running.get()&&System.nanoTime()<until){pages.patch(selected.ownerId(),id,Map.of("revision",version,"body","acknowledged "+version));version++;Thread.sleep(10);}return version;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IllegalStateException(interrupted);}});
            assertTrue(entered.await(5,java.util.concurrent.TimeUnit.SECONDS));
            try{for(int i=0;i<5;i++){
                var snapshot=service.backup(store,false);var ledger=service.backup(journal,true);var candidate=target();candidate.service.restoreMember(store,snapshot.id(),journal,ledger.id(),selected.ownerId());
                var stored=candidate.db.queryForMap("SELECT revision,body,page_json FROM dim_pages WHERE id=?",id);long revision=((Number)stored.get("revision")).longValue();versions.add(revision);
                var structured=new tools.jackson.databind.ObjectMapper().readValue(stored.get("page_json").toString(),Map.class);assertEquals(revision,((Number)structured.get("revision")).longValue());assertEquals(stored.get("body"),structured.get("body"));
                assertEquals(revision,candidate.db.queryForObject("SELECT MAX(revision) FROM dim_page_revisions WHERE page_id=?",Long.class,id));assertEquals(1,candidate.db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));
            }}finally{running.set(false);}
            assertTrue(writer.get(10,java.util.concurrent.TimeUnit.SECONDS)>1);assertTrue(versions.size()>1,"Snapshots must observe distinct acknowledged revisions");
        }
    }
    @Test void preservesLegacyMemberIdentifiersInDeletionLedger()throws Exception {
        String owner="legacy-member",email="legacy-backup@example.test";users.insertUser(Map.of("id",owner,"email",email,"name","기존 회원","passwordHash",encoder.encode(password)));users.createWorkspace(owner,"{\"spaces\":[],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(owner);var snapshot=service.backup(store,false);clock.advance(1);retention.request(new AccountPrincipal(users.findUser(email)),Map.of("password",password,"confirmation","탈퇴"));var latest=service.backup(journal,true);var target=target();target.service.restore(store,snapshot.id(),journal,latest.id());assertEquals("DELETION_PENDING",target.db.queryForObject("SELECT status FROM dim_users WHERE id=?",String.class,owner));
    }
    @Autowired CustomerPortalService portals;
    @Test void restoresCustomerQaDataButReinitializesInvitationsAndReappliesReporterDeletion()throws Exception {
        var owner=account();var a=account();var b=account();
        var metadata=new tools.jackson.databind.ObjectMapper().readValue(users.load(owner.ownerId()).get("payload").toString(),Map.class);
        metadata.put("projects",List.of(Map.of("id","A","name","고객 프로젝트")));
        db.update("UPDATE dim_workspaces SET payload=? WHERE owner_id=?",new tools.jackson.databind.ObjectMapper().writeValueAsString(metadata),owner.ownerId());
        String portal=((Map<?,?>)portals.create(owner.ownerId(),Map.of("projectId","A"))).get("id").toString();
        for(var customer:List.of(a,b)){portals.invite(owner.ownerId(),portal,Map.of("email",customer.getUsername()));portals.accept(customer.ownerId(),portal);portals.submit(customer.ownerId(),portal,Map.of("title",customer.ownerId(),"details","고객 QA 본문","kind","BUG"));}
        portals.invite(owner.ownerId(),portal,Map.of("email","pending-backup@example.test"));
        var full=service.backup(store,false);var ledger=service.backup(journal,true);var restored=target();restored.service.restore(store,full.id(),journal,ledger.id());
        assertEquals(1,restored.db.queryForObject("SELECT COUNT(*) FROM dim_customer_portals",Integer.class));assertEquals(2,restored.db.queryForObject("SELECT COUNT(*) FROM dim_portal_qas",Integer.class));assertEquals(0,restored.db.queryForObject("SELECT COUNT(*) FROM dim_portal_members",Integer.class));assertEquals(0,restored.db.queryForObject("SELECT COUNT(*) FROM dim_portal_email_invites",Integer.class));
        var selected=target();selected.service.restoreMember(store,full.id(),journal,ledger.id(),owner.ownerId());for(String table:List.of("dim_customer_portals","dim_portal_members","dim_portal_qas"))assertEquals(0,selected.db.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));
        retention.request(a,Map.of("password",password,"confirmation","탈퇴"));clock.advance(7*86400);retention.purgeDue();var latest=service.backup(journal,true);var reapplied=target();reapplied.service.restore(store,full.id(),journal,latest.id());
        assertEquals(0,reapplied.db.queryForObject("SELECT COUNT(*) FROM dim_portal_qas WHERE reporter_id=?",Integer.class,a.ownerId()));assertEquals(1,reapplied.db.queryForObject("SELECT COUNT(*) FROM dim_portal_qas WHERE reporter_id=?",Integer.class,b.ownerId()));
    }

}
