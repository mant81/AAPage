package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import java.net.*;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:security-tests;MODE=MariaDB;DB_CLOSE_DELAY=-1")
class WorkspaceSecurityTest {
    @Autowired Environment environment;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean MailDelivery mail;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean AuthService authServiceSpy;
    private final Map<String,String> inbox = new java.util.concurrent.ConcurrentHashMap<>();
    private final ObjectMapper json = new ObjectMapper();
    private Browser a;
    private Browser b;

    @BeforeEach
    void setup() throws Exception {
        doAnswer(invocation -> {
            inbox.put(invocation.getArgument(0), invocation.getArgument(2)); return null;
        }).when(mail).send(anyString(), anyString(), anyString());
        a = registered();
        b = registered();
    }

    private Browser registered() throws Exception {
        Browser browser = new Browser();
        String email = UUID.randomUUID() + "@example.test";
        String password = "Test-password-" + UUID.randomUUID();
        browser.email=email; browser.password=password;
        assertEquals(202, browser.call("POST", "/api/register",
            Map.of("termsAccepted","true","privacyAccepted","true","legalVersion","2026-12-01","email", email, "password", password, "name", "검증 사용자"), false, true).statusCode());
        assertEquals(200,browser.call("POST","/api/auth/verify",Map.of("token",token(email,"verify")),false,true).statusCode());
        assertEquals(200, browser.call("POST", "/api/login",
            Map.of("username", email, "password", password), true, true).statusCode());
        return browser;
    }

    private Map<String, Object> state() {
        return Map.of("schemaVersion", 1, "spaces", List.of(Map.of("id", "s1", "name", "개인")),
            "pages", List.of(Map.of("id", "p1", "space", "s1", "parent", "", "title", "비공개 문서", "body", "private")),
            "tasks", List.of(), "events", List.of(), "notifications", List.of(), "trash", List.of());
    }

    @Test
    void authenticationCsrfAndLogout() throws Exception {
        transferRoutesRequireCsrfAndOwnerAndNeverCacheDownloads();
        assertEquals(401, new Browser().call("GET", "/api/workspace", null, false, false).statusCode());
        var staticModule=new Browser().call("GET","/calendar.js",null,false,false);assertEquals(200,staticModule.statusCode());assertTrue(staticModule.body().contains("DIMCalendarOnRender"));
        assertEquals(403, a.call("PUT", "/api/workspace", Map.of("revision", 0, "data", state()), false, false).statusCode());
        assertEquals(204, a.call("POST", "/api/logout", null, false, true).statusCode());
        assertEquals(401, a.call("GET", "/api/me", null, false, false).statusCode());
    }


    void transferRoutesRequireCsrfAndOwnerAndNeverCacheDownloads()throws Exception {
        var body=Map.of("password",a.password,"format","json");
        assertEquals(401,new Browser().call("GET","/api/data-transfers",null,false,false).statusCode());
        assertEquals(403,a.call("POST","/api/exports",body,false,false).statusCode());
        assertEquals(403,a.call("POST","/api/exports",Map.of("password","Wrong-password-fixture","format","json"),false,true).statusCode());
        var created=json.readTree(a.call("POST","/api/exports",body,false,true).body());String id=created.get("id").asString(),token=created.get("token").asString();
        assertEquals(404,b.call("POST","/api/exports/"+id+"/download",Map.of("token",token),false,true).statusCode());
        var download=a.call("POST","/api/exports/"+id+"/download",Map.of("token",token),false,true);
        assertEquals(200,download.statusCode());assertTrue(download.headers().firstValue("Cache-Control").orElse("").contains("no-store"));assertEquals("DIMPage",json.readTree(download.body()).get("format").asString());
        assertEquals(410,a.call("POST","/api/exports/"+id+"/download",Map.of("token",token),false,true).statusCode());
        assertFalse(a.call("GET","/api/data-transfers",null,false,false).body().contains(token));assertFalse(b.call("GET","/api/data-transfers",null,false,false).body().contains(id));
        assertEquals(403,a.call("POST","/api/imports/preview",Map.of(),false,false).statusCode());
    }

    @Test
    void ownerIsolationAndRevisionConflict() throws Exception {
        assertEquals(400,a.call("PUT","/api/workspace",Map.of("revision",0,"data",Map.of("vault",Map.of("secret","clear-text-fixture"))),false,true).statusCode());
        assertEquals(200, a.call("PUT", "/api/workspace", Map.of("revision", 0, "data", state()), false, true).statusCode());
        var isolated = json.readTree(b.call("GET", "/api/workspace", null, false, false).body());
        assertTrue(isolated.get("data").get("pages").isEmpty());
        assertEquals(1,isolated.get("data").get("spaces").size());
        assertEquals(409, a.call("PUT", "/api/workspace", Map.of("revision", 0, "data", state()), false, true).statusCode());
        String owner = json.readTree(a.call("GET", "/api/me", null, false, false).body()).get("id").asText();
        assertEquals(200, b.call("PUT", "/api/workspace",
            Map.of("protocolVersion", 2, "revision", 0, "owner_id", owner, "data", Map.of("tasks", List.of())), false, true).statusCode());
        var retained = json.readTree(a.call("GET", "/api/workspace", null, false, false).body());
        assertEquals("비공개 문서", retained.get("data").get("pages").get(0).get("title").asText());
        assertEquals(1, retained.get("revision").asLong());
        pageRoutesUseSessionOwnerAndRejectLegacyWholeSnapshotAfterCutover();
    }

    @Test
    void cyclesAndCrossSpaceParentsAreRejected() throws Exception {
        var cyclic = Map.of("pages", List.of(Map.of("id", "p1", "space", "s1", "parent", "p1")));
        assertEquals(400, a.call("PUT", "/api/workspace", Map.of("revision", 0, "data", cyclic), false, true).statusCode());
        var crossSpace = Map.of("pages", List.of(Map.of("id", "p1", "space", "s1", "parent", "p2"),
            Map.of("id", "p2", "space", "s2", "parent", "")));
        assertEquals(400, a.call("PUT", "/api/workspace", Map.of("revision", 0, "data", crossSpace), false, true).statusCode());
        var untouched = json.readTree(a.call("GET", "/api/workspace", null, false, false).body());
        assertEquals(0, untouched.get("revision").asLong());
    }

    private void pageRoutesUseSessionOwnerAndRejectLegacyWholeSnapshotAfterCutover() throws Exception {
        var workspace=json.readTree(a.call("GET","/api/workspace",null,false,false).body());
        String space=workspace.get("data").get("spaces").get(0).get("id").asText();
        var created=a.call("POST","/api/pages",Map.of("space",space,"title","API 소유 문서"),false,true);
        assertEquals(200,created.statusCode());String id=json.readTree(created.body()).get("id").asText();
        assertEquals(401,new Browser().call("GET","/api/pages/"+id,null,false,false).statusCode());
        assertEquals(404,b.call("GET","/api/pages/"+id,null,false,false).statusCode());
        assertEquals(404,b.call("PATCH","/api/pages/"+id,Map.of("revision",1,"title","침범"),false,true).statusCode());
        assertEquals(403,a.call("PATCH","/api/pages/"+id,Map.of("revision",1,"title","CSRF"),false,false).statusCode());
        assertEquals(200,a.call("PATCH","/api/pages/"+id,Map.of("revision",1,"title","변경"),false,true).statusCode());
        assertEquals(409,a.call("PATCH","/api/pages/"+id,Map.of("revision",1,"title","오래된 변경"),false,true).statusCode());
        assertEquals(409,a.call("PUT","/api/workspace",Map.of("revision",0,"data",state()),false,true).statusCode());
        assertEquals(400,a.call("PUT","/api/workspace",Map.of("protocolVersion",2,"revision",0,"data",Map.of("tasks",List.of(Map.of("id",List.of("injected\"attribute"),"page",id)))),false,true).statusCode());
        assertEquals(200,a.call("GET","/api/pages/"+id+"/revisions/1",null,false,false).statusCode());
        assertEquals(404,b.call("GET","/api/pages/"+id+"/revisions/1",null,false,false).statusCode());
        var taskResponse=a.call("POST","/api/tasks",Map.of("page",id,"title","API 업무"),false,true);
        assertEquals(200,taskResponse.statusCode());String taskId=json.readTree(taskResponse.body()).get("id").asText();
        assertEquals(404,b.call("GET","/api/tasks/"+taskId,null,false,false).statusCode());
        assertEquals(403,a.call("DELETE","/api/tasks/"+taskId,Map.of("revision",1),false,false).statusCode());
        assertEquals(200,a.call("PATCH","/api/tasks/"+taskId,Map.of("revision",1,"status","완료"),false,true).statusCode());
        var eventResponse=a.call("POST","/api/events",Map.of("page",id,"title","API 일정","timezone","UTC","localStart","2026-12-01T10:00","localEnd","2026-12-01T11:00"),false,true);
        assertEquals(200,eventResponse.statusCode());String eventId=json.readTree(eventResponse.body()).get("id").asText();
        assertEquals(404,b.call("GET","/api/events/"+eventId,null,false,false).statusCode());
        assertEquals(403,a.call("DELETE","/api/events/"+eventId,Map.of("revision",1),false,false).statusCode());
        assertEquals(200,a.call("GET","/api/calendar?from=2026-12-01&to=2026-12-08&timezone=UTC",null,false,false).statusCode());
        assertEquals(200,a.call("GET","/api/notifications",null,false,false).statusCode());

    }

    private String token(String email, String purpose) {
        var matcher = java.util.regex.Pattern.compile("[?]" + purpose + "=([A-Za-z0-9_-]+)").matcher(inbox.get(email));
        assertTrue(matcher.find()); return matcher.group(1);
    }

    @Test
    void verificationIsSingleUseAndResendInvalidatesPreviousLink() throws Exception {
        String email=UUID.randomUUID()+"@example.test";
        var body=Map.of("termsAccepted","true","privacyAccepted","true","legalVersion","2026-12-01","email",email,"name","인증 검증","password","Test-password-valid-2026");
        assertEquals(202,a.call("POST","/api/register",body,false,true).statusCode());
        assertEquals(401,new Browser().call("POST","/api/login",
            Map.of("username",email,"password","Test-password-valid-2026"),true,true).statusCode());
        String old=token(email,"verify");
        assertEquals(202,a.call("POST","/api/auth/resend",Map.of("email",email),false,true).statusCode());
        assertEquals(400,a.call("POST","/api/auth/verify",Map.of("token",old),false,true).statusCode());
        String current=token(email,"verify");
        assertEquals(200,a.call("POST","/api/auth/verify",Map.of("token",current),false,true).statusCode());
        assertEquals(400,a.call("POST","/api/auth/verify",Map.of("token",current),false,true).statusCode());
    }

    @Test
    void passwordResetIsSingleUseAndRevokesAllExistingSessions() throws Exception {
        Browser second=new Browser();
        assertEquals(200,second.call("POST","/api/login",Map.of("username",a.email,"password",a.password),true,true).statusCode());
        assertEquals(202,b.call("POST","/api/auth/forgot-password",Map.of("email",a.email),false,true).statusCode());
        String reset=token(a.email,"reset"), next="New-password-test-2026";
        var body=Map.of("token",reset,"password",next);
        assertEquals(200,b.call("POST","/api/auth/reset-password",body,false,true).statusCode());
        assertEquals(400,b.call("POST","/api/auth/reset-password",body,false,true).statusCode());
        assertEquals(401,a.call("GET","/api/me",null,false,false).statusCode());
        assertEquals(401,second.call("GET","/api/workspace",null,false,false).statusCode());
        assertEquals(401,second.call("POST","/api/login",Map.of("username",a.email,"password",a.password),true,true).statusCode());
        assertEquals(200,second.call("POST","/api/login",Map.of("username",a.email,"password",next),true,true).statusCode());
    }

    @Test
    void expiredTokensAreRejectedAndUnknownEmailHasSameResponse() throws Exception {
        assertEquals(202,a.call("POST","/api/auth/forgot-password",Map.of("email",a.email),false,true).statusCode());
        String reset=token(a.email,"reset");
        jdbc.update("UPDATE dim_auth_tokens SET expires_at=? WHERE owner_id=(SELECT id FROM dim_users WHERE email=?)",
            java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(60)), a.email);
        assertEquals(400,a.call("POST","/api/auth/reset-password",Map.of("token",reset,"password","New-password-valid-2026"),false,true).statusCode());
        assertEquals(202,a.call("POST","/api/auth/forgot-password",Map.of("email","unknown@example.test"),false,true).statusCode());
        assertEquals(202,a.call("POST","/api/register",Map.of("termsAccepted","true","privacyAccepted","true","legalVersion","2026-12-01","email",a.email,"name","중복","password","Test-password-valid-2026"),false,true).statusCode());
        assertFalse(inbox.containsKey("unknown@example.test"));
    }

    @Test
    void changePasswordRequiresReauthenticationAndRevokeSessionsWorks() throws Exception {
        assertEquals(403,a.call("POST","/api/auth/change-password",Map.of("currentPassword","incorrect","newPassword","New-password-valid-2026"),false,true).statusCode());
        assertEquals(204,a.call("POST","/api/auth/change-password",Map.of("currentPassword",a.password,"newPassword","New-password-valid-2026"),false,true).statusCode());
        assertEquals(401,a.call("GET","/api/me",null,false,false).statusCode());
        assertEquals(204,b.call("POST","/api/auth/revoke-sessions",null,false,true).statusCode());
        assertEquals(401,b.call("GET","/api/me",null,false,false).statusCode());
    }

    @Test
    void mailFailureRollsBackSignupAndAllowsRetry() throws Exception {
        String email=UUID.randomUUID()+"@example.test";
        doThrow(new IllegalStateException("delivery unavailable")).when(mail).send(eq(email),anyString(),anyString());
        var signup=Map.of("termsAccepted","true","privacyAccepted","true","legalVersion","2026-12-01","email",email,"password","Test-password-valid-2026","name","메일 실패 검증");
        assertEquals(503,new Browser().call("POST","/api/register",signup,false,true).statusCode());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dim_users WHERE email=?",Integer.class,email));
        doAnswer(invocation->{inbox.put(email,invocation.getArgument(2));return null;})
            .when(mail).send(eq(email),anyString(),anyString());
        assertEquals(202,new Browser().call("POST","/api/register",signup,false,true).statusCode());
    }

    @Test
    void sessionFixationAndNewDeviceAuditUseSeparateOpaqueDeviceIdentity() throws Exception {
        String owner=json.readTree(a.call("GET","/api/me",null,false,false).body()).get("id").asText();
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM dim_audit WHERE owner_id=? AND action='LOGIN_NEW_DEVICE'",Integer.class,owner));
        String before=a.sessionCookie();
        assertEquals(200,a.call("POST","/api/login",Map.of("username",a.email,"password",a.password),true,true).statusCode());
        assertTrue(!Objects.equals(before,a.sessionCookie()),"Authentication must rotate the session ID");
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM dim_audit WHERE owner_id=? AND action='LOGIN_NEW_DEVICE'",Integer.class,owner));
        var second=new Browser();
        assertEquals(200,second.call("POST","/api/login",Map.of("username",a.email,"password",a.password),true,true).statusCode());
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM dim_audit WHERE owner_id=? AND action='LOGIN_NEW_DEVICE'",Integer.class,owner));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM dim_auth_devices WHERE owner_id=?",Integer.class,owner));
    }

    @Test
    void concurrentTokenIssuanceAndConsumptionAreSerialized() throws Exception {
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var gate=new java.util.concurrent.CountDownLatch(1);
            var first=executor.submit(()->{gate.await();return a.call("POST","/api/auth/forgot-password",Map.of("email",a.email),false,true).statusCode();});
            var second=executor.submit(()->{gate.await();return b.call("POST","/api/auth/forgot-password",Map.of("email",a.email),false,true).statusCode();});
            gate.countDown();
            assertEquals(202,first.get(15,java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(202,second.get(15,java.util.concurrent.TimeUnit.SECONDS));
            String owner=json.readTree(a.call("GET","/api/me",null,false,false).body()).get("id").asText();
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM dim_auth_tokens WHERE owner_id=? AND purpose='RESET' AND used_at IS NULL",Integer.class,owner));
            String reset=token(a.email,"reset");
            var start=new java.util.concurrent.CountDownLatch(1);
            var body=Map.of("token",reset,"password","Concurrent-reset-test-2026");
            var consumed=executor.submit(()->{start.await();return b.call("POST","/api/auth/reset-password",body,false,true).statusCode();});
            var competing=executor.submit(()->{start.await();return new Browser().call("POST","/api/auth/reset-password",body,false,true).statusCode();});
            start.countDown();
            assertEquals(Set.of(200,400),Set.of(consumed.get(15,java.util.concurrent.TimeUnit.SECONDS),competing.get(15,java.util.concurrent.TimeUnit.SECONDS)));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM dim_audit WHERE owner_id=? AND action='PASSWORD_RESET'",Integer.class,owner));
        }
    }

    @Test
    void securityAuditFailureDoesNotLeaveAnAuthenticatedSession() throws Exception {
        String owner=json.readTree(a.call("GET","/api/me",null,false,false).body()).get("id").asText();
        doThrow(new IllegalStateException("fixture failure")).when(authServiceSpy).login(eq(owner),anyString());
        assertEquals(503,a.call("POST","/api/login",Map.of("username",a.email,"password",a.password),true,true).statusCode());
        assertEquals(401,a.call("GET","/api/me",null,false,false).statusCode());
    }

    private class Browser {
        String email;
        String password;
        String sessionCookie() {
            return ((CookieManager)client.cookieHandler().orElseThrow()).getCookieStore().getCookies().stream()
                .filter(cookie->cookie.getName().equals("JSESSIONID")).map(HttpCookie::getValue).findFirst().orElse("");
        }
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

        HttpResponse<String> call(String method, String path, Map<String, ?> body, boolean form, boolean csrf) throws Exception {
            String base = "http://127.0.0.1:" + environment.getProperty("local.server.port");
            var builder = HttpRequest.newBuilder(URI.create(base + path));
            if (csrf && !method.equals("GET")) {
                var token = json.readTree(call("GET", "/api/csrf", null, false, false).body());
                builder.header(token.get("headerName").asText(), token.get("token").asText());
            }
            String content = "";
            if (body != null) {
                builder.header("Content-Type", form ? "application/x-www-form-urlencoded" : "application/json");
                content = form ? body.entrySet().stream().map(entry ->
                    URLEncoder.encode(entry.getKey(), java.nio.charset.StandardCharsets.UTF_8) + "=" +
                    URLEncoder.encode(entry.getValue().toString(), java.nio.charset.StandardCharsets.UTF_8))
                    .collect(java.util.stream.Collectors.joining("&")) : json.writeValueAsString(body);
            }
            return client.send(builder.method(method, HttpRequest.BodyPublishers.ofString(content)).build(),
                HttpResponse.BodyHandlers.ofString());
        }
    }
}
