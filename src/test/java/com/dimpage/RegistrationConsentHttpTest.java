package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.net.*;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=jdbc:h2:mem:registration-consent;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.scheduling.enabled=false"})
class RegistrationConsentHttpTest {
 @Autowired Environment environment;@Autowired JdbcTemplate db;@MockitoBean MailDelivery mail;
 @Test @SuppressWarnings("unchecked") void requiresSeparateCurrentConsentBeforeWritingAccountOrMailAndPublishesNotices()throws Exception {
  String base="http://127.0.0.1:"+environment.getProperty("local.server.port");var json=new ObjectMapper();var client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
  var csrf=json.readValue(client.send(HttpRequest.newBuilder(URI.create(base+"/api/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString()).body(),Map.class);
  var body=new LinkedHashMap<String,Object>(Map.of("email",UUID.randomUUID()+"@example.test","name","consent fixture","password","Consent-fixture-password-2026"));
  for(int attempt=0;attempt<3;attempt++){
   if(attempt==1){body.put("termsAccepted","true");body.put("legalVersion","2026-12-01");}
   if(attempt==2){body.put("privacyAccepted","true");body.put("legalVersion","old-version");}
   var result=client.send(HttpRequest.newBuilder(URI.create(base+"/api/register")).header("Content-Type","application/json").header(csrf.get("headerName").toString(),csrf.get("token").toString()).POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());assertEquals(400,result.statusCode());
  }
  assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_users",Integer.class));org.mockito.Mockito.verifyNoInteractions(mail);
  body.put("legalVersion","2026-12-01");var accepted=client.send(HttpRequest.newBuilder(URI.create(base+"/api/register")).header("Content-Type","application/json").header(csrf.get("headerName").toString(),csrf.get("token").toString()).POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());assertEquals(202,accepted.statusCode());
  assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dim_audit WHERE action IN ('TERMS_2026_12_01','PRIVACY_2026_12_01')",Integer.class));
  for(String path:List.of("/terms.html","/privacy.html")){var result=client.send(HttpRequest.newBuilder(URI.create(base+path)).GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(200,result.statusCode());assertTrue(result.body().contains("최석순"));assertTrue(result.body().contains("mant@nate.com"));}
  for(String path:List.of("/health/live","/health/ready"))assertEquals(200,client.send(HttpRequest.newBuilder(URI.create(base+path)).GET().build(),HttpResponse.BodyHandlers.ofString()).statusCode());
 }
}
