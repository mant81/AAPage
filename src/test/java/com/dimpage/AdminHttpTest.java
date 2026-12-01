package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bouncycastle.util.encoders.Base32;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=jdbc:h2:mem:admin-http;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.admin.mfa-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=","dimpage.reminders.enabled=false"})
class AdminHttpTest {
    @Autowired Environment environment;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired PageService pages;@Autowired PasswordEncoder encoder;@Autowired JdbcTemplate jdbc;@MockitoBean MailDelivery mail;
    final ObjectMapper json=new ObjectMapper();final String password="HTTP-admin-fixture-password-2026";
    class Browser {
        final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
        final HttpClient http=HttpClient.newBuilder().cookieHandler(cookies).followRedirects(HttpClient.Redirect.NEVER).build();
        Map<String,Object> csrf;
        String base(){return "http://127.0.0.1:"+environment.getProperty("local.server.port");}
        @SuppressWarnings("unchecked") HttpResponse<String> call(String method,String path,Object body,boolean token,boolean form) throws Exception {
            if(token&&csrf==null)csrf=json.readValue(call("GET","/api/csrf",null,false,false).body(),Map.class);
            var builder=HttpRequest.newBuilder(URI.create(base()+path));if(token)builder.header(csrf.get("headerName").toString(),csrf.get("token").toString());
            String text=body==null?"":form?((Map<String,String>)body).entrySet().stream().map(e->URLEncoder.encode(e.getKey(),StandardCharsets.UTF_8)+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&")):json.writeValueAsString(body);
            builder.header("Content-Type",form?"application/x-www-form-urlencoded":"application/json");builder.method(method,HttpRequest.BodyPublishers.ofString(text));return http.send(builder.build(),HttpResponse.BodyHandlers.ofString());
        }
        HttpResponse<String> get(String path) throws Exception{return call("GET",path,null,false,false);}
        HttpResponse<String> post(String path,Object body) throws Exception{return call("POST",path,body,true,false);}
        Map<String,Object> object(HttpResponse<String> response){return TransferFormat.object(json.readValue(response.body(),Map.class));}
        void login(String email) throws Exception {assertEquals(200,call("POST","/api/login",Map.of("username",email,"password",password),true,true).statusCode());csrf=null;}
    }
    record Account(String id,String email,Browser browser){}
    Account account(boolean operator) throws Exception {
        String id=UUID.randomUUID().toString(),email=id+"@example.test";users.insertUser(Map.of("id",id,"email",email,"name",operator?"Operator fixture":"Member fixture","passwordHash",encoder.encode(password)));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");auth.verify(id);if(operator)jdbc.update("INSERT INTO dim_admin_roles(owner_id,created_ms) VALUES(?,?)",id,System.currentTimeMillis());var browser=new Browser();browser.login(email);return new Account(id,email,browser);
    }
    @Test void membersCannotElevateThroughUiMetadataOrDirectEndpoints() throws Exception {
        assertEquals(401,new Browser().get("/api/admin/overview").statusCode());var member=account(false);var browser=member.browser;
        assertEquals(403,browser.get("/admin").statusCode());assertEquals(403,browser.get("/api/admin/auth").statusCode());assertEquals(403,browser.post("/api/admin/auth/enroll",Map.of("password",password)).statusCode());
        var workspace=browser.object(browser.get("/api/workspace"));assertEquals(200,browser.call("PUT","/api/workspace",Map.of("protocolVersion",2,"revision",workspace.get("revision"),"data",Map.of("operator",true,"role","OPERATOR")),true,false).statusCode());
        assertEquals(false,browser.object(browser.get("/api/me")).get("operator"));assertEquals(403,browser.get("/api/admin/users").statusCode());
        var another=new Browser();assertEquals(202,another.post("/api/register",Map.of("termsAccepted","true","privacyAccepted","true","legalVersion","2026-12-01","email",UUID.randomUUID()+"@example.test","password",password,"name","role spoof","operator",true,"role","OPERATOR")).statusCode());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dim_admin_roles WHERE owner_id=?",Integer.class,member.id));
    }
    @Test void realSessionMfaStatusManagementRecoveryRevocationAndPrivacy() throws Exception {
        var operator=account(true);var member=account(false);var browser=operator.browser;var target=member.browser;
        String page=pages.create(member.id,Map.of("space","s","title","ADMIN-PRIVATE-TITLE","body","ADMIN-PRIVATE-BODY")).get("id").toString();
        assertEquals(403,browser.get("/api/admin/overview").statusCode());assertEquals(403,browser.call("POST","/api/admin/auth/enroll",Map.of("password",password),false,false).statusCode());
        var start=browser.post("/api/admin/auth/enroll",Map.of("password",password));assertEquals(200,start.statusCode());assertTrue(start.headers().firstValue("Cache-Control").orElse("").contains("no-store"));var setup=browser.object(start);
        String seed=setup.get("secret").toString(),otp=AdminTotp.code(Base32.decode(seed),System.currentTimeMillis()/30000,6);String before=browser.cookies.getCookieStore().getCookies().toString();
        var confirmed=browser.post("/api/admin/auth/confirm",Map.of("code",otp));assertEquals(200,confirmed.statusCode());assertFalse(before.equals(browser.cookies.getCookieStore().getCookies().toString()),"MFA must rotate the session identifier");
        var codes=(List<?>)browser.object(confirmed).get("recoveryCodes");assertEquals(10,codes.size());assertEquals(true,browser.object(browser.get("/api/admin/auth")).get("verified"));
        var overview=browser.get("/api/admin/overview");assertEquals(200,overview.statusCode());assertEquals("NOT_CONFIGURED",browser.object(overview).get("backupStatus"));
        var listing=browser.get("/api/admin/users?q="+URLEncoder.encode(member.email,StandardCharsets.UTF_8));assertEquals(200,listing.statusCode());
        for(String forbidden:List.of(seed,"passwordHash","ciphertext","ADMIN-PRIVATE-TITLE","ADMIN-PRIVATE-BODY")){assertFalse(listing.body().contains(forbidden));assertFalse(overview.body().contains(forbidden));}
        assertEquals(404,browser.get("/api/pages/"+page).statusCode());
        var suspend=Map.of("password",password,"status","SUSPENDED","revision",0,"reason","SECURITY_INCIDENT");assertEquals(200,browser.call("PATCH","/api/admin/users/"+member.id+"/status",suspend,true,false).statusCode());assertEquals(401,target.get("/api/me").statusCode());
        assertEquals(409,browser.call("PATCH","/api/admin/users/"+member.id+"/status",suspend,true,false).statusCode());
        assertEquals(200,browser.call("PATCH","/api/admin/users/"+member.id+"/status",Map.of("password",password,"status","ACTIVE","revision",1,"reason","USER_REQUEST"),true,false).statusCode());assertEquals(401,target.get("/api/me").statusCode());target.csrf=null;target.login(member.email);assertTrue(target.get("/api/pages/"+page).body().contains("ADMIN-PRIVATE-BODY"));
        var audit=browser.get("/api/admin/audit");assertTrue(audit.body().contains("ADMIN_USER_SUSPENDED"));assertTrue(audit.body().contains("ADMIN_USER_REACTIVATED"));assertFalse(audit.body().contains(seed));assertFalse(audit.body().contains("ADMIN-PRIVATE-BODY"));
        assertEquals(200,browser.post("/api/admin/auth/lock",Map.of()).statusCode());assertEquals(403,browser.get("/api/admin/overview").statusCode());assertEquals(200,browser.get("/api/me").statusCode());
        assertEquals(403,browser.post("/api/admin/auth/verify",Map.of("password",password,"code",otp)).statusCode());
        assertEquals(200,browser.post("/api/admin/auth/verify",Map.of("password",password,"recovery",codes.getFirst())).statusCode());assertEquals(200,browser.post("/api/admin/auth/lock",Map.of()).statusCode());assertEquals(403,browser.post("/api/admin/auth/verify",Map.of("password",password,"recovery",codes.getFirst())).statusCode());
        assertEquals(200,browser.post("/api/admin/auth/verify",Map.of("password",password,"recovery",codes.get(1))).statusCode());
        jdbc.update("UPDATE dim_admin_roles SET enabled=FALSE,revision=revision+1 WHERE owner_id=?",operator.id);assertEquals(403,browser.get("/admin").statusCode());assertEquals(403,browser.get("/api/admin/overview").statusCode());assertEquals(false,browser.object(browser.get("/api/me")).get("operator"));
    }
}
