package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.bouncycastle.util.encoders.Base32;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:member-mfa;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.member.mfa-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=","dimpage.reminders.enabled=false","dimpage.retention.enabled=false"})
@Import(AdminDomainTest.TimeConfiguration.class)
class MemberMfaTest {
 @Autowired MemberMfaService service;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired PasswordEncoder encoder;@Autowired JdbcTemplate db;@Autowired AdminDomainTest.MutableClock clock;
 final String password="Member-fixture-password-2026";
 @BeforeEach void reset(){clock.now.set(Instant.parse("2026-11-30T00:00:00Z"));}
 AccountPrincipal account(){String id=UUID.randomUUID().toString(),email=id+"@example.test";users.insertUser(Map.of("id",id,"email",email,"name","회원 MFA 검증","passwordHash",encoder.encode(password)));users.createWorkspace(id,"{}");auth.verify(id);return new AccountPrincipal(users.findUser(email));}
 AccountPrincipal current(AccountPrincipal p){return new AccountPrincipal(users.findUser(p.getUsername()));}
 String code(String secret){return AdminTotp.code(Base32.decode(secret),clock.millis()/30000,6);}
 void status(int expected,Runnable action){assertEquals(expected,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
 record Enrolled(AccountPrincipal p,String secret,List<?> codes){}
 Enrolled enrolled(){var p=account();var start=(Map<?,?>)service.enroll(p,"session",Map.of("password",password));String secret=start.get("secret").toString();var result=(Map<?,?>)service.confirm(p,"session",Map.of("code",code(secret)));return new Enrolled(current(p),secret,(List<?>)result.get("recoveryCodes"));}
 @Test void registrationBindsSessionExpiresAndRevokesPriorSessions(){var p=account();var start=(Map<?,?>)service.enroll(p,"a",Map.of("password",password));String secret=start.get("secret").toString();status(403,()->service.confirm(p,"b",Map.of("code",code(secret))));assertFalse(service.enabled(p.ownerId()));clock.advance(301);status(403,()->service.confirm(p,"a",Map.of("code",code(secret))));var e=enrolled();assertTrue(service.enabled(e.p.ownerId()));assertEquals(10,e.codes.size());assertEquals(1L,e.p.sessionVersion());assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_member_recovery WHERE code_hash=?",Integer.class,e.codes.getFirst()));status(401,()->service.status(new AccountPrincipal(Map.of("id",e.p.ownerId(),"email",e.p.getUsername(),"passwordHash","unused","sessionVersion",0,"verifiedAt",new Object(),"status","ACTIVE"))));}
 @Test void totpCannotBeReplayedOrUsedTwiceConcurrently()throws Exception{var e=enrolled();status(403,()->service.verify(e.p,Map.of("code",code(e.secret))));clock.advance(30);String code=code(e.secret);try(var pool=Executors.newFixedThreadPool(2)){var start=new CountDownLatch(1);Callable<Integer> operation=()->{start.await();try{service.verify(e.p,Map.of("code",code));return 200;}catch(ResponseStatusException err){return err.getStatusCode().value();}};var a=pool.submit(operation);var b=pool.submit(operation);start.countDown();assertEquals(Set.of(200,403),Set.of(a.get(),b.get()));}}
 @Test void failureLockPersistsAcrossSessionsThenExpires(){var e=enrolled();for(int i=0;i<4;i++)status(403,()->service.verify(e.p,Map.of("code","wrong")));status(429,()->service.verify(e.p,Map.of("code","wrong")));status(429,()->service.verify(current(e.p),Map.of("recovery",e.codes.getFirst())));clock.advance(901);service.verify(current(e.p),Map.of("recovery",e.codes.getFirst()));status(403,()->service.verify(current(e.p),Map.of("recovery",e.codes.getFirst())));}
 @Test void renewalReplacesCodesAndDisableRequiresPasswordAndFactor(){var e=enrolled();clock.advance(30);var result=(Map<?,?>)service.renew(e.p,Map.of("password",password,"code",code(e.secret)));var next=current(e.p);status(401,()->service.status(e.p));status(403,()->service.verify(next,Map.of("recovery",e.codes.getLast())));List<?> codes=(List<?>)result.get("recoveryCodes");status(403,()->service.disable(next,Map.of("password","wrong","recovery",codes.getFirst())));assertTrue(service.enabled(next.ownerId()));service.disable(next,Map.of("password",password,"recovery",codes.getFirst()));assertFalse(service.enabled(next.ownerId()));status(401,()->service.status(next));assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_member_recovery WHERE owner_id=?",Integer.class,next.ownerId()));}
 @Test void passwordResetDoesNotDisableMfaOrGrantOperatorRole(){var e=enrolled();auth.password(e.p.ownerId(),encoder.encode("New-fixture-password-2026"));assertTrue(service.enabled(e.p.ownerId()));status(401,()->service.verify(e.p,Map.of("recovery",e.codes.getFirst())));service.verify(current(e.p),Map.of("recovery",e.codes.getFirst()));assertFalse(AccountPrincipal.isOperator(users.findUser(e.p.getUsername())));}
}
