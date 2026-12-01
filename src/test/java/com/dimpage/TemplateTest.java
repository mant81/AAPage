package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:templates;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.reminders.enabled=false","dimpage.retention.enabled=false"})
class TemplateTest {
 @Autowired TemplateService service;@Autowired WorkspaceMapper users;@Autowired PageService pages;@Autowired JdbcTemplate db;final ObjectMapper json=new ObjectMapper();
 String owner(){String id=UUID.randomUUID().toString();users.insertUser(Map.of("id",id,"email",id+"@example.test","name","템플릿 검증","passwordHash","fixture-unused"));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");return id;}
 void status(int expected,Runnable action){assertEquals(expected,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
 @Test void builtinCreatesIndependentPagesAndIdempotentRetriesWithoutSharingTaskIds(){String owner=owner();var body=Map.<String,Object>of("id","new-a","space","s","revision",1);var a=service.instantiate(owner,"builtin-meeting",body);assertEquals(a,service.instantiate(owner,"builtin-meeting",body));var b=service.instantiate(owner,"builtin-meeting",Map.of("id","new-b","space","s","revision",1));assertEquals(2,pages.allPages(owner).size());assertFalse(TaskLinks.items(a.get("content")).keySet().equals(TaskLinks.items(b.get("content")).keySet()));assertEquals(1,TaskLinks.items(a.get("content")).size());pages.patch(owner,"new-a",Map.of("revision",1,"title","수정"));status(409,()->service.instantiate(owner,"builtin-meeting",body));status(404,()->service.instantiate(owner,"builtin-daily",Map.of("id","bad","space","foreign","revision",1)));}
 @Test void personalTemplateSanitizesPrivateReferencesAndIsolatesMembersAndConflicts(){
  String owner=owner(),other=owner();var target=pages.create(owner,Map.of("space","s","title","연결 대상"));String ref=UUID.randomUUID().toString();
  var content=Map.of("type","doc","content",List.of(Map.of("type","paragraph","content",List.of(Map.of("type","text","text","링크 표시","marks",List.of(Map.of("type","link","attrs",Map.of("href","/?page="+target.get("id")))))))));
  var source=pages.create(owner,Map.of("space","s","title","원본","body","링크 표시","content",content,"vaultRefs",List.of(ref),"tags",List.of("메모")));
  var t=service.save(owner,"personal",Map.of("name","개인","description","설명","page",source.get("id")));assertEquals(4,service.list(owner).size());assertEquals(3,service.list(other).size());String serialized=json.writeValueAsString(t);assertFalse(serialized.contains(ref));assertFalse(serialized.contains("/?page="));assertFalse(serialized.contains("vaultRefs"));
  status(404,()->service.instantiate(other,"personal",Map.of("id","steal","space","s","revision",1)));status(404,()->service.save(other,"stolen",Map.of("name","침입","page",source.get("id"))));status(404,()->service.delete(other,"personal",1));
  var updated=service.save(owner,"personal",Map.of("name","새 이름","page",source.get("id"),"revision",1));assertEquals(2L,updated.get("revision"));status(409,()->service.save(owner,"personal",Map.of("name","오래된 이름","page",source.get("id"),"revision",1)));status(409,()->service.delete(owner,"personal",1));service.delete(owner,"personal",2);assertEquals(3,service.list(owner).size());assertEquals(2,pages.allPages(owner).size());
 }
 @Test void rejectsBuiltinMutationAndUnusableOrOversizedSources(){String owner=owner();var p=pages.create(owner,Map.of("space","s","title","원본"));status(409,()->service.save(owner,"builtin-daily",Map.of("name","변조","page",p.get("id"))));status(409,()->service.delete(owner,"builtin-daily",1));status(400,()->service.save(owner,"invalid",Map.of("name","x".repeat(201),"page",p.get("id"))));status(409,()->service.instantiate(owner,"builtin-daily",Map.of("id","invalid","space","s","revision",99)));assertEquals(1,pages.allPages(owner).size());}
}
