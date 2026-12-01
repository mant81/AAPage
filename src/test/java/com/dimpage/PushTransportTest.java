package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.util.*;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.jce.interfaces.*;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import nl.martijndwars.webpush.Utils;
import org.junit.jupiter.api.Test;
class PushTransportTest {
 @Test void preparesEncryptedRfc8291AndSignedVapidWithoutNetwork()throws Exception{
  Security.addProvider(new BouncyCastleProvider());var gen=KeyPairGenerator.getInstance("ECDH","BC");gen.initialize(new ECGenParameterSpec("prime256v1"));var sender=gen.generateKeyPair();var receiver=gen.generateKeyPair();var b64=Base64.getUrlEncoder().withoutPadding();String pub=b64.encodeToString(Utils.encode((ECPublicKey)sender.getPublic())),priv=b64.encodeToString(Utils.encode((ECPrivateKey)sender.getPrivate()));var transport=new PushTransport(pub,priv,"mailto:ops@example.test");var request=transport.prepare("https://fcm.googleapis.com/fcm/send/fixture",b64.encodeToString(Utils.encode((ECPublicKey)receiver.getPublic())),b64.encodeToString(new byte[16]),"generic fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  assertTrue(transport.available());assertEquals("aes128gcm",request.headers().firstValue("Content-Encoding").orElseThrow());assertEquals(Duration.ofSeconds(5),request.timeout().orElseThrow());assertTrue(request.bodyPublisher().orElseThrow().contentLength()>14);String authorization=request.headers().firstValue("Authorization").orElseThrow();assertTrue(authorization.startsWith("vapid t="));String token=authorization.substring(8).split(",")[0];var claims=new JwtConsumerBuilder().setVerificationKey(sender.getPublic()).setExpectedAudience("https://fcm.googleapis.com").setExpectedSubject("mailto:ops@example.test").setRequireExpirationTime().build().processToClaims(token);assertEquals("mailto:ops@example.test",claims.getSubject());
 }
}
