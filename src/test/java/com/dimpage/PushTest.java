package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import nl.martijndwars.webpush.Utils;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:push;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.push.storage-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=","dimpage.push.enabled=false","dimpage.reminders.enabled=false","dimpage.retention.enabled=false"})
@Import(AdminDomainTest.TimeConfiguration.class)
class PushTest {
 @Autowired PushService service;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired PageService pages;@Autowired ReminderEngine engine;@Autowired JdbcTemplate db;@Autowired AdminDomainTest.MutableClock clock;@MockitoBean PushTransport transport;
 @BeforeEach void reset(){clock.now.set(Instant.parse("2026-11-30T00:00:00Z"));when(transport.available()).thenReturn(true);when(transport.publicKey()).thenReturn("public-fixture");}
 String owner(){String id=UUID.randomUUID().toString();users.insertUser(Map.of("id",id,"email",id+"@example.test","name","푸시 검증","passwordHash","fixture-unused"));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(id);pages.snapshot(id);return id;}
 Map<String,Object> subscription(String suffix)throws Exception{Security.addProvider(new BouncyCastleProvider());var gen=KeyPairGenerator.getInstance("ECDH","BC");gen.initialize(new ECGenParameterSpec("prime256v1"));var pair=gen.generateKeyPair();return Map.of("endpoint","https://fcm.googleapis.com/fcm/send/fixture-"+suffix,"keys",Map.of("p256dh",Base64.getUrlEncoder().withoutPadding().encodeToString(Utils.encode((ECPublicKey)pair.getPublic())),"auth",Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16])));}
 void note(String owner){engine.insertNotification(owner,Map.of("id",UUID.randomUUID().toString(),"title","private fixture title","text","private fixture body"),null,clock.millis(),null);}
 int jobs(String owner,String state){return db.queryForObject("SELECT COUNT(*) FROM dim_push_jobs WHERE owner_id=? AND state=?",Integer.class,owner,state);}
 @Test void encryptsSubscriptionRejectsArbitraryUrlsAndTransfersOnlyExactEndpoint()throws Exception{String owner=owner(),other=owner();var sub=subscription(UUID.randomUUID().toString());var id=(Map<?,?>)service.subscribe(owner,sub);assertEquals(id,service.subscribe(owner,sub));String capsule=db.queryForObject("SELECT capsule FROM dim_push_subscriptions WHERE owner_id=?",String.class,owner);assertFalse(capsule.contains(sub.get("endpoint").toString()));assertFalse(service.list(owner).toString().contains("https://"));var bad=new LinkedHashMap<>(sub);bad.put("endpoint","http://127.0.0.1/internal");assertEquals(400,assertThrows(ResponseStatusException.class,()->service.subscribe(owner,bad)).getStatusCode().value());service.unsubscribe(other,id.get("id").toString());assertEquals(1,((List<?>)service.list(owner)).size());service.subscribe(other,sub);assertEquals(0,((List<?>)service.list(owner)).size());assertEquals(1,((List<?>)service.list(other)).size());}
 @Test void queuesOnlyNewNotificationsAndDeliversFixedPayloadAtMostOncePerClaim()throws Exception{String owner=owner();note(owner);clock.advance(1);service.subscribe(owner,subscription(UUID.randomUUID().toString()));service.scan();assertEquals(0,jobs(owner,"PENDING"));note(owner);service.scan();service.scan();assertEquals(1,jobs(owner,"PENDING"));when(transport.send(anyString(),anyString(),anyString(),any())).thenReturn(201);try(var pool=Executors.newFixedThreadPool(2)){var a=pool.submit(service::deliver);var b=pool.submit(service::deliver);a.get();b.get();}assertEquals(1,jobs(owner,"DELIVERED"));var payload=org.mockito.ArgumentCaptor.forClass(byte[].class);verify(transport,times(1)).send(anyString(),anyString(),anyString(),payload.capture());assertFalse(new String(payload.getValue(),java.nio.charset.StandardCharsets.UTF_8).contains("private"));assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dim_notifications WHERE owner_id=?",Integer.class,owner));}
 @Test void retryAndGoneSubscriptionKeepInAppNotification()throws Exception{String owner=owner();service.subscribe(owner,subscription(UUID.randomUUID().toString()));note(owner);service.scan();when(transport.send(anyString(),anyString(),anyString(),any())).thenReturn(503);service.deliver();assertEquals(1,jobs(owner,"PENDING"));clock.advance(61);when(transport.send(anyString(),anyString(),anyString(),any())).thenReturn(410);service.deliver();assertEquals(0,((List<?>)service.list(owner)).size());assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM dim_notifications WHERE owner_id=?",Integer.class,owner));}
 @Test void notificationRemovalCascadesQueuedPushJobs()throws Exception{String owner=owner();service.subscribe(owner,subscription(UUID.randomUUID().toString()));note(owner);service.scan();assertEquals(1,jobs(owner,"PENDING"));db.update("DELETE FROM dim_notifications WHERE owner_id=?",owner);assertEquals(0,jobs(owner,"PENDING"));}
 @Test void repeatedNetworkFailureStopsAfterFiveAttemptsAndKeepsInApp()throws Exception{String owner=owner();service.subscribe(owner,subscription(UUID.randomUUID().toString()));note(owner);service.scan();when(transport.send(anyString(),anyString(),anyString(),any())).thenThrow(new java.io.IOException("fixture network failure"));for(int attempt=0;attempt<5;attempt++){service.deliver();clock.advance(4000);}assertEquals(1,jobs(owner,"FAILED"));assertEquals(0,jobs(owner,"PENDING"));assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM dim_notifications WHERE owner_id=?",Integer.class,owner));}
}
