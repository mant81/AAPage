package com.dimpage;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.security.*;
import java.util.*;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import nl.martijndwars.webpush.*;

@Component
public class PushTransport {
 private final Prepared signer;private final String publicKey;
 private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
 private static class Prepared extends AbstractPushService<Prepared>{Prepared(String pub,String priv,String subject)throws GeneralSecurityException{super(pub,priv,subject);}nl.martijndwars.webpush.HttpRequest prepare(Notification notification)throws Exception{return prepareRequest(notification,Encoding.AES128GCM);}}
 public PushTransport(@Value("${dimpage.push.public-key:}")String pub,@Value("${dimpage.push.private-key:}")String priv,@Value("${dimpage.push.subject:}")String subject){
  Security.addProvider(new BouncyCastleProvider());publicKey=pub;
  if(pub.isBlank()&&priv.isBlank()&&subject.isBlank()){signer=null;return;}
  try{var uri=URI.create(subject);if(!Set.of("mailto","https").contains(uri.getScheme()))throw new IllegalArgumentException();signer=new Prepared(pub,priv,subject);if(!Utils.verifyKeyPair(signer.getPrivateKey(),signer.getPublicKey()))throw new IllegalArgumentException();}
  catch(Exception e){throw new IllegalStateException("웹 푸시 VAPID 설정을 확인하세요.");}
 }
 public boolean available(){return signer!=null;}
 public String publicKey(){return publicKey;}
 java.net.http.HttpRequest prepare(String endpoint,String p256dh,String auth,byte[] payload)throws Exception{
  var prepared=signer.prepare(new Notification(endpoint,p256dh,auth,payload,300));
  var builder=java.net.http.HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(5)).POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(prepared.getBody()));prepared.getHeaders().forEach(builder::header);
  return builder.build();
 }
 public int send(String endpoint,String p256dh,String auth,byte[] payload)throws Exception{return client.send(prepare(endpoint,p256dh,auth,payload),HttpResponse.BodyHandlers.discarding()).statusCode();}
}
