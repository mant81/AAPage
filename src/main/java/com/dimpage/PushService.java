package com.dimpage;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
public class PushService {
 private final JdbcTemplate db;private final PushTransport transport;private final Clock clock;private final TransactionTemplate tx;private final SecretKey key;private final ObjectMapper json=new ObjectMapper();private final SecureRandom random=new SecureRandom();
 public PushService(JdbcTemplate db,PushTransport transport,Clock clock,PlatformTransactionManager manager,@Value("${dimpage.push.storage-key:}")String configured){this.db=db;this.transport=transport;this.clock=clock;tx=new TransactionTemplate(manager);if(configured.isBlank())key=null;else try{byte[] value=Base64.getDecoder().decode(configured);if(value.length!=32)throw new IllegalArgumentException();key=new SecretKeySpec(value,"AES");Arrays.fill(value,(byte)0);}catch(IllegalArgumentException e){throw new IllegalStateException("웹 푸시 저장 키는 Base64 32바이트여야 합니다.");}}
 public boolean available(){return key!=null&&transport.available();}
 public Object config(){return Map.of("configured",available(),"publicKey",available()?transport.publicKey():"");}
 private static String digest(String endpoint){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException();}}
 static void validate(Map<String,Object> body){
  try{if(!body.keySet().equals(Set.of("endpoint","keys")))throw new IllegalArgumentException();String endpoint=Objects.toString(body.get("endpoint"),"");URI uri=URI.create(endpoint);if(endpoint.length()>4096||!"https".equals(uri.getScheme())||!Set.of("fcm.googleapis.com","updates.push.services.mozilla.com","web.push.apple.com").contains(uri.getHost())||!(uri.getPort()==-1||uri.getPort()==443)||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null)throw new IllegalArgumentException();
   var keys=TransferFormat.object(body.get("keys"));if(!keys.keySet().equals(Set.of("p256dh","auth"))||keys.get("p256dh").toString().length()>100||keys.get("auth").toString().length()>40)throw new IllegalArgumentException();byte[] p=Base64.getUrlDecoder().decode(keys.get("p256dh").toString()),auth=Base64.getUrlDecoder().decode(keys.get("auth").toString());if(p.length!=65||p[0]!=4||auth.length!=16)throw new IllegalArgumentException();nl.martijndwars.webpush.Utils.loadPublicKey(p);
  }catch(Exception e){fail(400,"지원 브라우저의 푸시 구독 형식을 확인하세요.");}
 }
 private byte[] aad(String owner){return ("DIMPage:push:v1:"+owner).getBytes(StandardCharsets.UTF_8);}
 private String encrypt(String owner,Map<String,Object> value){try{byte[] iv=new byte[12];random.nextBytes(iv);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv));c.updateAAD(aad(owner));return Base64.getEncoder().encodeToString(iv)+"."+Base64.getEncoder().encodeToString(c.doFinal(json.writeValueAsBytes(value)));}catch(Exception e){throw new IllegalStateException("푸시 구독 암호화에 실패했습니다.");}}
 private Map<String,Object> decrypt(String owner,String value){try{String[] parts=value.split("\\.");Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.getDecoder().decode(parts[0])));c.updateAAD(aad(owner));return TransferFormat.object(json.readValue(c.doFinal(Base64.getDecoder().decode(parts[1])),Map.class));}catch(Exception e){throw new IllegalStateException("푸시 구독 무결성 검사를 실패했습니다.");}}
 public Object list(String owner){return db.queryForList("SELECT id,created_ms,endpoint_hash FROM dim_push_subscriptions WHERE owner_id=? ORDER BY created_ms",owner).stream().map(r->Map.of("id",r.get("id"),"createdAt",r.get("created_ms"),"endpointHash",r.get("endpoint_hash"))).toList();}
 public Object subscribe(String owner,Map<String,Object> value){if(!available())fail(503,"웹 푸시가 아직 설정되지 않았습니다.");validate(value);String hash=digest(value.get("endpoint").toString());return tx.execute(s->{
  if(db.queryForList("SELECT id FROM dim_users WHERE id=? AND status='ACTIVE' AND verified_at IS NOT NULL FOR UPDATE",owner).isEmpty())fail(401,"다시 로그인하세요.");
  var existing=db.queryForList("SELECT owner_id,id FROM dim_push_subscriptions WHERE endpoint_hash=?",hash);
  if(!existing.isEmpty()){var row=existing.getFirst();if(owner.equals(row.get("owner_id"))){db.update("UPDATE dim_push_subscriptions SET capsule=? WHERE owner_id=? AND id=?",encrypt(owner,value),owner,row.get("id"));return Map.of("id",row.get("id"));}remove(row.get("owner_id").toString(),row.get("id").toString());}
  if(db.queryForObject("SELECT COUNT(*) FROM dim_push_subscriptions WHERE owner_id=?",Integer.class,owner)>=5)fail(409,"회원당 푸시 연결은 5개까지 가능합니다.");String id=UUID.randomUUID().toString();db.update("INSERT INTO dim_push_subscriptions(owner_id,id,endpoint_hash,capsule,created_ms) VALUES(?,?,?,?,?)",owner,id,hash,encrypt(owner,value),clock.millis());return Map.of("id",id);
 });}
 private void remove(String owner,String id){db.update("DELETE FROM dim_push_jobs WHERE owner_id=? AND subscription_id=?",owner,id);db.update("DELETE FROM dim_push_subscriptions WHERE owner_id=? AND id=?",owner,id);}
 public void unsubscribe(String owner,String id){tx.executeWithoutResult(s->remove(owner,PageContent.id(id)));}
 public void scan(){if(!available())return;tx.executeWithoutResult(s->{
  db.update("UPDATE dim_push_jobs SET state='PENDING' WHERE state='SENDING' AND lease_ms<=?",clock.millis());
  var pending=db.queryForList("SELECT n.owner_id,n.id AS notification_id,s.id AS subscription_id FROM dim_notifications n JOIN dim_push_subscriptions s ON s.owner_id=n.owner_id JOIN dim_users u ON u.id=n.owner_id WHERE u.status='ACTIVE' AND n.read_ms IS NULL AND n.created_ms>=s.created_ms AND n.created_ms>=? AND NOT EXISTS(SELECT 1 FROM dim_push_jobs j WHERE j.owner_id=n.owner_id AND j.notification_id=n.id AND j.subscription_id=s.id) ORDER BY n.created_ms LIMIT 100",clock.millis()-7*RetentionService.DAY);
  for(var p:pending)db.update("INSERT INTO dim_push_jobs(owner_id,id,subscription_id,notification_id,state,due_ms) VALUES(?,?,?,?,'PENDING',?)",p.get("owner_id"),UUID.randomUUID().toString(),p.get("subscription_id"),p.get("notification_id"),clock.millis());
 });}
 public void deliver(){if(!available())return;for(var ref:db.queryForList("SELECT owner_id,id FROM dim_push_jobs WHERE state='PENDING' AND due_ms<=? ORDER BY due_ms LIMIT 10",clock.millis())){
  String owner=ref.get("owner_id").toString(),id=ref.get("id").toString();var job=tx.execute(s->{if(db.update("UPDATE dim_push_jobs SET state='SENDING',lease_ms=?,attempts=attempts+1 WHERE owner_id=? AND id=? AND state='PENDING' AND due_ms<=?",clock.millis()+30000,owner,id,clock.millis())!=1)return null;var rows=db.queryForList("SELECT j.subscription_id,j.attempts,s.capsule FROM dim_push_jobs j JOIN dim_push_subscriptions s ON s.owner_id=j.owner_id AND s.id=j.subscription_id JOIN dim_users u ON u.id=j.owner_id JOIN dim_notifications n ON n.owner_id=j.owner_id AND n.id=j.notification_id WHERE j.owner_id=? AND j.id=? AND u.status='ACTIVE' AND n.read_ms IS NULL",owner,id);if(rows.isEmpty()){db.update("UPDATE dim_push_jobs SET state='CANCELLED' WHERE owner_id=? AND id=?",owner,id);return null;}return rows.getFirst();});
  if(job==null)continue;int status=0;try{var subscription=decrypt(owner,job.get("capsule").toString());var keys=TransferFormat.object(subscription.get("keys"));status=transport.send(subscription.get("endpoint").toString(),keys.get("p256dh").toString(),keys.get("auth").toString(),"{\"title\":\"DIMPage 알림\",\"body\":\"앱에서 새 알림을 확인하세요.\",\"url\":\"/\"}".getBytes(StandardCharsets.UTF_8));}catch(Exception failure){if(failure instanceof InterruptedException)Thread.currentThread().interrupt();}
  final int result=status;tx.executeWithoutResult(s->{if(result==404||result==410){remove(owner,job.get("subscription_id").toString());return;}int attempts=((Number)job.get("attempts")).intValue();String state=result>=200&&result<300?"DELIVERED":attempts>=5||(result>=400&&result<500&&result!=429)?"FAILED":"PENDING";db.update("UPDATE dim_push_jobs SET state=?,due_ms=? WHERE owner_id=? AND id=? AND state='SENDING'",state,clock.millis()+Math.min(1800,30L*(1L<<attempts))*1000,owner,id);});
 }}
 private static void fail(int status,String message){throw new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
