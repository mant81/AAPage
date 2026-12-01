package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:attachments;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.reminders.enabled=false","dimpage.retention.enabled=false"})
class AttachmentTest {
 @Autowired AttachmentService service;@Autowired WorkspaceMapper users;@Autowired PageService pages;@Autowired JdbcTemplate db;
 String owner(){String id=UUID.randomUUID().toString();users.insertUser(Map.of("id",id,"email",id+"@example.test","name","첨부 검증","passwordHash","fixture-unused"));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"개인\"}],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");return id;}
 Map<String,Object> envelope(){return Map.of("format","DIMPageEncryptedAttachment","version",1,"kdf","PBKDF2-SHA256","iterations",600000,"salt",Base64.getEncoder().encodeToString(new byte[16]),"iv",Base64.getEncoder().encodeToString(new byte[12]),"ciphertext",Base64.getEncoder().encodeToString(new byte[32]));}
 void status(int expected,Runnable action){assertEquals(expected,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
 @Test void encryptedPayloadIsIsolatedImmutableAndIdempotent(){String owner=owner(),other=owner();var page=pages.create(owner,Map.of("space","s","title","첨부 페이지"));String id=page.get("id").toString();var body=Map.<String,Object>of("label","암호문","envelope",envelope());var saved=(Map<?,?>)service.upload(owner,id,"attachment",body);assertEquals(saved,service.upload(owner,id,"attachment",body));assertEquals(envelope(),service.get(owner,"attachment"));status(404,()->service.get(other,"attachment"));status(404,()->service.list(other,id));status(409,()->service.upload(owner,id,"attachment",Map.of("label","변경","envelope",envelope())));status(409,()->service.delete(owner,"attachment","stale"));service.delete(owner,"attachment",saved.get("digest"));status(404,()->service.get(owner,"attachment"));}
 @Test void enforcesEnvelopeLimitsAndTrashBoundaries(){String owner=owner();String page=pages.create(owner,Map.of("space","s","title","파일 한도")).get("id").toString();status(400,()->service.upload(owner,page,"plaintext",Map.of("envelope",Map.of("name","비밀","bytes","plaintext"))));for(int i=0;i<20;i++)service.upload(owner,page,"attachment-"+i,Map.of("envelope",envelope()));status(413,()->service.upload(owner,page,"overflow",Map.of("envelope",envelope())));var trash=pages.deletePage(owner,page,Map.of("revision",1));status(404,()->service.get(owner,"attachment-0"));pages.restoreTrash(owner,trash.get("id").toString());assertEquals(envelope(),service.get(owner,"attachment-0"));}
}
