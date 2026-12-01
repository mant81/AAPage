package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=jdbc:h2:mem:http-boundary;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.scheduling.enabled=false"})
class HttpBoundaryTest {
 @Autowired Environment environment;@Autowired WorkspaceMapper users;@Autowired AuthMapper auth;@Autowired PasswordEncoder passwords;@Autowired PageService pages;@Autowired TaskService tasks;@Autowired CalendarService calendar;@Autowired ReminderMapper reminders;@Autowired AttachmentService attachments;@Autowired TemplateService templates;@Autowired ShareService shares;@Autowired TransferService transfers;@Autowired JdbcTemplate db;@Autowired RequestMappingHandlerMapping routes;
 final ObjectMapper json=new ObjectMapper();final String password="Boundary-fixture-password-2026",secret="BOUNDARY-PRIVATE-CONTENT-"+UUID.randomUUID();
 class Browser {
  final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();Map<?,?> csrf;
  String base(){return "http://127.0.0.1:"+environment.getProperty("local.server.port");}
  HttpResponse<String> call(String method,String path,Object body,boolean withCsrf)throws Exception {
   if(withCsrf&&csrf==null)csrf=json.readValue(client.send(HttpRequest.newBuilder(URI.create(base()+"/api/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString()).body(),Map.class);
   var request=HttpRequest.newBuilder(URI.create(base()+path)).timeout(Duration.ofSeconds(15));if(withCsrf)request.header(csrf.get("headerName").toString(),csrf.get("token").toString());
   request.header("Content-Type","application/json");request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));return client.send(request.build(),HttpResponse.BodyHandlers.ofString());
  }
  void login(String email)throws Exception {call("GET","/api/csrf",null,true);var result=client.send(HttpRequest.newBuilder(URI.create(base()+"/api/login")).header(csrf.get("headerName").toString(),csrf.get("token").toString()).header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString("username="+URLEncoder.encode(email,java.nio.charset.StandardCharsets.UTF_8)+"&password="+URLEncoder.encode(password,java.nio.charset.StandardCharsets.UTF_8))).build(),HttpResponse.BodyHandlers.ofString());assertEquals(200,result.statusCode());csrf=null;}
 }
 record Member(String id,String email,String space,Browser browser){}
 Member member()throws Exception {String id=UUID.randomUUID().toString(),email=id+"@example.test",space="space-"+id;users.insertUser(Map.of("id",id,"email",email,"name","boundary fixture","passwordHash",passwords.encode(password)));users.createWorkspace(id,json.writeValueAsString(Map.of("spaces",List.of(Map.of("id",space,"name","private")),"pages",List.of(),"tasks",List.of(),"events",List.of(),"notifications",List.of(),"trash",List.of())));auth.verify(id);var browser=new Browser();browser.login(email);return new Member(id,email,space,browser);}
 @Test void everyMappedPrivateApiRejectsAnonymousAndEveryMutationRequiresCsrf()throws Exception {
  var anonymous=new Browser();int protectedCount=0,mutationCount=0;
  Set<String> publicPaths=Set.of("/api/csrf","/api/register","/api/auth/config","/api/auth/verify","/api/auth/resend","/api/auth/forgot-password","/api/auth/reset-password");
  for(var mapping:routes.getHandlerMethods().keySet())for(String pattern:mapping.getPatternValues()) {
   if(!pattern.startsWith("/api/"))continue;
   for(var verb:mapping.getMethodsCondition().getMethods()) {
    String method=verb.name(),path=pattern.replaceAll("\\{[^}]+}","fixture-resource");
    if(!publicPaths.contains(pattern)){var response=anonymous.call(method,path,method.equals("GET")?null:Map.of("revision",1),true);assertEquals(401,response.statusCode(),method+" "+pattern);protectedCount++;}
    if(!Set.of("GET","HEAD","OPTIONS").contains(method)){assertEquals(403,anonymous.call(method,path,Map.of(),false).statusCode(),"CSRF "+method+" "+pattern);mutationCount++;}
   }
  }
  assertTrue(protectedCount>60);assertTrue(mutationCount>30);System.out.println("HTTP_BOUNDARY_AUTH mappedPrivate="+protectedCount+" mutationCsrf="+mutationCount);
 }
 @Test void foreignIdsAndValidTransferCapabilitiesNeverOverrideSessionOwner()throws Exception {
  var a=member();var b=member();var invited=member();String page=pages.create(a.id,Map.of("space",a.space,"title",secret,"body",secret,"tags",List.of("private-tag"))).get("id").toString();String otherPage=pages.create(b.id,Map.of("space",b.space,"title","own member page")).get("id").toString();
  String task=tasks.create(a.id,Map.of("page",page,"title",secret,"due",LocalDate.now(ZoneOffset.UTC).plusDays(1).toString(),"remindMinutes",5)).get("id").toString();
  var start=LocalDateTime.now(ZoneOffset.UTC).plusHours(1).withNano(0);String event=calendar.create(a.id,Map.of("page",page,"title",secret,"timezone","UTC","localStart",start.toString(),"localEnd",start.plusHours(1).toString(),"remindMinutes",5)).get("id").toString();
  String reminder=reminders.jobs(a.id).getFirst().get("id").toString(),note=UUID.randomUUID().toString();calendar.activity(a.id,Map.of("id",note,"page",page,"title",secret,"text",secret));
  String template=UUID.randomUUID().toString();templates.save(a.id,template,Map.of("page",page,"name",secret));
  String attachment=UUID.randomUUID().toString();var envelope=Map.of("format","DIMPageEncryptedAttachment","version",1,"kdf","PBKDF2-SHA256","iterations",600000,"salt",Base64.getEncoder().encodeToString(new byte[16]),"iv",Base64.getEncoder().encodeToString(new byte[12]),"ciphertext",Base64.getEncoder().encodeToString(new byte[32]));attachments.upload(a.id,page,attachment,Map.of("label",secret,"envelope",envelope));
  String share=((Map<?,?>)shares.invite(a.id,page,invited.email)).get("id").toString();
  var export=transfers.export(users.findUser(a.email),Map.of("password",password,"format","json"));var manifest=json.readValue(transfers.download(a.id,export.get("id").toString(),export.get("token")).bytes(),Map.class);
  var exported=transfers.export(users.findUser(a.email),Map.of("password",password,"format","json"));var imported=transfers.preview(users.findUser(a.email),Map.of("password",password,"mode","copy","manifest",manifest));
  var body=new LinkedHashMap<String,Object>(Map.of("revision",1,"page",page,"space",a.space,"id",UUID.randomUUID().toString(),"title","attack","name","attack","minutes",5,"requestId","boundary","scope","all","parent",page));body.put("owner",a.id);body.put("digest","0".repeat(64));body.put("envelope",envelope);
  var probes=new ArrayList<String[]>();
  for(String method:List.of("GET","PATCH","DELETE")) {probes.add(new String[]{method,"/api/pages/"+page});probes.add(new String[]{method,"/api/tasks/"+task});probes.add(new String[]{method,"/api/events/"+event});}
  for(String suffix:List.of("move","duplicate","restore"))probes.add(new String[]{"POST","/api/pages/"+page+"/"+suffix});
  probes.add(new String[]{"GET","/api/pages/"+page+"/revisions"});probes.add(new String[]{"GET","/api/pages/"+page+"/revisions/1"});
  for(String method:List.of("PATCH","DELETE"))probes.add(new String[]{method,"/api/spaces/"+a.space});
  probes.add(new String[]{"GET","/api/pages/"+page+"/attachments"});probes.add(new String[]{"PUT","/api/pages/"+page+"/attachments/"+attachment});probes.add(new String[]{"GET","/api/attachments/"+attachment});probes.add(new String[]{"DELETE","/api/attachments/"+attachment});
  probes.add(new String[]{"GET","/api/pages/"+page+"/shares"});probes.add(new String[]{"POST","/api/pages/"+page+"/shares"});
  probes.add(new String[]{"POST","/api/shares/"+share+"/accept"});probes.add(new String[]{"GET","/api/shares/"+share+"/page"});probes.add(new String[]{"PATCH","/api/shares/"+share+"/page"});probes.add(new String[]{"DELETE","/api/shares/"+share});
  probes.add(new String[]{"PUT","/api/templates/"+template});probes.add(new String[]{"DELETE","/api/templates/"+template});probes.add(new String[]{"POST","/api/templates/"+template+"/pages"});
  for(String suffix:List.of("read","snooze"))probes.add(new String[]{"POST","/api/notifications/"+note+"/"+suffix});probes.add(new String[]{"POST","/api/reminders/"+reminder+"/retry"});
  for(var probe:probes){Object requestBody=probe[0].equals("GET")?null:body;if(probe[1].startsWith("/api/events/"))requestBody=Map.of("revision",1,"scope","all","title","attack");if(probe[0].equals("POST")&&probe[1].endsWith("/shares"))requestBody=Map.of("email",invited.email);var result=b.browser.call(probe[0],probe[1],requestBody,true);assertEquals(404,result.statusCode(),probe[0]+" "+probe[1]+" "+result.body());assertFalse(result.body().contains(secret));}
  assertEquals(404,b.browser.call("POST","/api/exports/"+exported.get("id")+"/download",Map.of("token",exported.get("token")),true).statusCode());
  assertEquals(404,b.browser.call("POST","/api/imports/"+imported.get("id")+"/commit",Map.of("token",imported.get("token")),true).statusCode());
  for(String path:List.of("/api/workspace","/api/pages","/api/spaces","/api/tasks","/api/events","/api/notifications","/api/reminders","/api/templates","/api/shares","/api/data-transfers","/api/search?q="+secret)) {var response=b.browser.call("GET",path,null,true);assertEquals(200,response.statusCode(),path);assertFalse(response.body().contains(secret),path);assertFalse(response.body().contains(exported.get("token").toString()),path);}
  for(String path:List.of("/api/admin/auth","/api/admin/overview","/api/admin/statistics","/api/admin/users","/api/admin/audit"))assertEquals(403,b.browser.call("GET",path,null,true).statusCode());
  // Owner forgery is ignored on a valid own-resource create; foreign owner must stay unchanged.
  int before=db.queryForObject("SELECT COUNT(*) FROM dim_pages WHERE owner_id=?",Integer.class,a.id);
  var forged=b.browser.call("POST","/api/pages",Map.of("space",b.space,"title","own forged-owner request","owner",a.id),true);assertEquals(200,forged.statusCode());assertEquals(before,db.queryForObject("SELECT COUNT(*) FROM dim_pages WHERE owner_id=?",Integer.class,a.id));
  assertEquals(200,a.browser.call("GET","/api/pages/"+page,null,true).statusCode());assertEquals(200,b.browser.call("GET","/api/pages/"+otherPage,null,true).statusCode());
  assertTrue(a.browser.call("GET","/api/notifications",null,true).body().contains(note));assertFalse(a.browser.call("GET","/api/notifications",null,true).body().contains(secret));
  System.out.println("HTTP_BOUNDARY_OWNER foreignResourceProbes="+(probes.size()+2)+" collectionPrivacy=11 adminDenied=5");
 }
}
