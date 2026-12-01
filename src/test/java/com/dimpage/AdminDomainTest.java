package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.bouncycastle.util.encoders.Base32;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:admin-domain;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.admin.mfa-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=","dimpage.reminders.enabled=false"})
@Import(AdminDomainTest.TimeConfiguration.class)
class AdminDomainTest {
    static class MutableClock extends Clock {
        final AtomicReference<Instant> now=new AtomicReference<>(Instant.parse("2026-11-30T00:00:00Z"));
        public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return now.get();}void advance(long seconds){now.updateAndGet(v->v.plusSeconds(seconds));}
    }
    @TestConfiguration static class TimeConfiguration {@Bean @Primary MutableClock adminClock(){return new MutableClock();}}
    @Autowired AdminService service;@Autowired AdminMapper mapper;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired PasswordEncoder encoder;@Autowired JdbcTemplate jdbc;@Autowired MutableClock clock;@Autowired PageService pages;
    final String password="Admin-fixture-password-2026";
    @BeforeEach void reset(){clock.now.set(Instant.parse("2026-11-30T00:00:00Z"));}
    AccountPrincipal account(boolean operator){String id=UUID.randomUUID().toString(),email=id+"@example.test";users.insertUser(Map.of("id",id,"email",email,"name","운영 검증","passwordHash",encoder.encode(password)));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(id);if(operator)jdbc.update("INSERT INTO dim_admin_roles(owner_id,created_ms) VALUES(?,?)",id,clock.millis());return new AccountPrincipal(users.findUser(email));}
    void status(int expected,Runnable action){assertEquals(expected,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
    String code(String secret){return AdminTotp.code(Base32.decode(secret),clock.millis()/30000,6);}
    record Enrolled(AccountPrincipal actor,String secret,AdminService.Confirmation confirmation){}
    Enrolled enrolled(){var actor=account(true);var start=service.enroll(actor,null,"session-a",password);String secret=start.get("secret").toString();return new Enrolled(actor,secret,service.confirm(actor,null,"session-a",code(secret)));}
    @Test void memberAndUnverifiedRoleAndExpiredGrantsCannotOperate() {
        var member=account(false);status(403,()->service.authStatus(member,null,"s"));
        var operator=account(true);status(403,()->service.users(operator,null,"","",""));assertFalse((Boolean)service.authStatus(operator,null,"s").get("enrolled"));
        var e=enrolled();assertNotNull(service.overview(e.actor,e.confirmation.grant()));clock.advance(601);status(403,()->service.overview(e.actor,e.confirmation.grant()));
        jdbc.update("UPDATE dim_users SET verified_at=NULL WHERE id=?",operator.ownerId());status(401,()->service.authStatus(operator,null,"s"));
    }
    @Test void enrollmentIsSessionBoundAndExpiredPendingNeverChangesActiveKey() {
        var operator=account(true);var start=service.enroll(operator,null,"a",password);String secret=start.get("secret").toString();
        status(403,()->service.confirm(operator,null,"b",code(secret)));assertNull(mapper.role(operator.ownerId()).get("secret"));
        clock.advance(301);status(403,()->service.confirm(operator,null,"a",code(secret)));assertNull(mapper.role(operator.ownerId()).get("secret"));
        var current=service.enroll(operator,null,"a",password);var confirmation=service.confirm(operator,null,"a",code(current.get("secret").toString()));
        assertEquals(10,confirmation.recoveryCodes().size());String encrypted=mapper.role(operator.ownerId()).get("secret").toString();assertFalse(encrypted.contains(secret));
        assertNull(mapper.role(operator.ownerId()).get("pending"));assertTrue((Boolean)service.authStatus(operator,confirmation.grant(),"a").get("verified"));
        for(String recovery:confirmation.recoveryCodes())assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dim_admin_recovery WHERE code_hash=?",Integer.class,recovery));
    }
    @Test void totpReplayAndRecoveryReplayAreRejectedAcrossConcurrentSessions() throws Exception {
        var e=enrolled();status(403,()->service.verify(e.actor,Map.of("password",password,"code",code(e.secret))));clock.advance(30);
        String otp=code(e.secret);try(var pool=Executors.newFixedThreadPool(2)){var ready=new CountDownLatch(1);Callable<Integer> attempt=()->{ready.await();try{service.verify(e.actor,Map.of("password",password,"code",otp));return 200;}catch(ResponseStatusException failure){return failure.getStatusCode().value();}};var a=pool.submit(attempt);var b=pool.submit(attempt);ready.countDown();assertEquals(Set.of(200,403),Set.of(a.get(),b.get()));}
        String recovery=e.confirmation.recoveryCodes().getFirst();assertNotNull(service.verify(e.actor,Map.of("password",password,"recovery",recovery)));status(403,()->service.verify(e.actor,Map.of("password",password,"recovery",recovery)));assertEquals(9,mapper.recoveryRemaining(e.actor.ownerId()));
    }
    @Test void failureLockSurvivesSessionReplacementAndRecoversAfterCooldown() {
        var e=enrolled();for(int i=0;i<4;i++)status(403,()->service.verify(e.actor,Map.of("password","Wrong-password-value","code","123456")));
        status(429,()->service.verify(e.actor,Map.of("password","Wrong-password-value","code","123456")));assertEquals(5,((Number)mapper.role(e.actor.ownerId()).get("failures")).intValue());
        var replacement=new AccountPrincipal(users.findUser(e.actor.getUsername()));status(429,()->service.verify(replacement,Map.of("password",password,"recovery",e.confirmation.recoveryCodes().getFirst())));
        clock.advance(901);assertNotNull(service.verify(replacement,Map.of("password",password,"code",code(e.secret))));assertEquals(0,((Number)mapper.role(e.actor.ownerId()).get("failures")).intValue());
    }
    @Test void roleRevocationPasswordAndMfaRotationInvalidateOldPrivilege() {
        var e=enrolled();var original=e.confirmation.grant();var pending=service.enroll(e.actor,original,"session-a",password);String newSecret=pending.get("secret").toString();
        assertEquals(original.roleRevision(),((Number)mapper.role(e.actor.ownerId()).get("revision")).longValue());
        var rotated=service.confirm(e.actor,original,"session-a",code(newSecret));status(403,()->service.overview(e.actor,original));assertNotNull(service.overview(e.actor,rotated.grant()));
        jdbc.update("UPDATE dim_admin_roles SET enabled=FALSE,revision=revision+1 WHERE owner_id=?",e.actor.ownerId());status(403,()->service.overview(e.actor,rotated.grant()));
        var other=enrolled();auth.revokeSessions(other.actor.ownerId());status(401,()->service.overview(other.actor,other.confirmation.grant()));
    }
    @Test void recoveryRenewalRequiresFreshFactorReplacesCodesAndInvalidatesGrants() {
        var e=enrolled();clock.advance(30);var result=service.renewRecovery(e.actor,e.confirmation.grant(),Map.of("password",password,"code",code(e.secret)));
        assertEquals(10,result.recoveryCodes().size());status(403,()->service.overview(e.actor,e.confirmation.grant()));
        status(403,()->service.verify(e.actor,Map.of("password",password,"recovery",e.confirmation.recoveryCodes().getFirst())));assertNotNull(service.verify(e.actor,Map.of("password",password,"recovery",result.recoveryCodes().getFirst())));
    }
    @Test void statusCasPreservesDataBlocksOperatorsAndRequiresFreshPasswordAndGrant() {
        var e=enrolled();var target=account(false);var page=pages.create(target.ownerId(),Map.of("space","s","title","DO-NOT-EXPOSE-ADMIN","body","PRIVATE-BODY-FIXTURE"));
        var body=Map.<String,Object>of("status","SUSPENDED","reason","SECURITY_INCIDENT","revision",0,"password",password);
        status(409,()->service.changeStatus(e.actor,e.confirmation.grant(),e.actor.ownerId(),body));var other=account(true);status(409,()->service.changeStatus(e.actor,e.confirmation.grant(),other.ownerId(),body));
        assertEquals("SUSPENDED",service.changeStatus(e.actor,e.confirmation.grant(),target.ownerId(),body).get("status"));status(409,()->service.changeStatus(e.actor,e.confirmation.grant(),target.ownerId(),body));
        assertEquals("PRIVATE-BODY-FIXTURE",pages.read(target.ownerId(),page.get("id").toString()).get("body"));
        var reactivate=Map.<String,Object>of("status","ACTIVE","reason","USER_REQUEST","revision",1,"password",password);assertEquals("ACTIVE",service.changeStatus(e.actor,e.confirmation.grant(),target.ownerId(),reactivate).get("status"));assertEquals(2,((Number)users.findUser(target.getUsername()).get("sessionVersion")).intValue());
        clock.advance(301);status(403,()->service.changeStatus(e.actor,e.confirmation.grant(),target.ownerId(),Map.of("status","SUSPENDED","reason","USER_REQUEST","revision",2,"password",password)));
    }
    @Test void operatorResponsesAndAuditExcludeMemberContentsAndAllSecrets() {
        var e=enrolled();var member=account(false);pages.create(member.ownerId(),Map.of("space","s","title","DO-NOT-EXPOSE-ADMIN","body","PRIVATE-BODY-FIXTURE"));
        var list=service.users(e.actor,e.confirmation.grant(),member.getUsername(),"ACTIVE","");String serialized=TransferFormat.JSON.writeValueAsString(Map.of("users",list,"overview",service.overview(e.actor,e.confirmation.grant()),"audit",service.audits(e.actor,e.confirmation.grant(),Long.MAX_VALUE,"~","")));
        for(String forbidden:List.of("passwordHash","secret_cipher","PRIVATE-BODY-FIXTURE","DO-NOT-EXPOSE-ADMIN",e.secret,e.confirmation.recoveryCodes().getFirst()))assertFalse(serialized.contains(forbidden),forbidden);
        assertEquals("NOT_CONFIGURED",service.overview(e.actor,e.confirmation.grant()).get("backupStatus"));assertTrue(((List<?>)list.get("items")).size()==1);
        assertFalse(AccountPrincipal.isOperator(users.findUser(member.getUsername())));
    }
    @Test void statisticsRequireElevationAndReturnOnlySevenDayAggregates(){
        var e=enrolled();status(403,()->service.statistics(e.actor,null));var stats=service.statistics(e.actor,e.confirmation.grant());assertEquals("UTC",stats.get("timezone"));assertEquals(7,((List<?>)stats.get("days")).size());assertTrue(((Map<?,?>)stats.get("footprint")).containsKey("attachments"));assertFalse(new tools.jackson.databind.ObjectMapper().writeValueAsString(stats).contains(e.actor.getUsername()));
    }
}
