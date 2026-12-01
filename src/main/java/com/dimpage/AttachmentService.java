package com.dimpage;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class AttachmentService {
 private final JdbcTemplate db;private final PageService pages;private final Clock clock;private final ObjectMapper json=new ObjectMapper();
 public AttachmentService(JdbcTemplate db,PageService pages,Clock clock){this.db=db;this.pages=pages;this.clock=clock;}
 private Map<String,Object> dto(Map<String,Object> r){return Map.of("id",r.get("id"),"label",r.get("label"),"digest",r.get("digest"),"size",r.get("byte_size"),"createdAt",r.get("created_ms"));}
 public Object list(String owner,String page){pages.inspect(owner,page);return db.queryForList("SELECT * FROM dim_attachments WHERE owner_id=? AND page_id=? ORDER BY created_ms,id",owner,page).stream().map(this::dto).toList();}
 private Map<String,Object> row(String owner,String id){var rows=db.queryForList("SELECT * FROM dim_attachments WHERE owner_id=? AND id=?",owner,PageContent.id(id));if(rows.isEmpty())fail(404,"첨부를 찾을 수 없습니다.");pages.inspect(owner,rows.getFirst().get("page_id").toString());return rows.getFirst();}
 public Object get(String owner,String id){return json.readValue(row(owner,id).get("envelope").toString(),Map.class);}
 public Object upload(String owner,String page,String id,Map<String,Object> body){
  pages.inspect(owner,page);PageContent.id(id);Object label=body.getOrDefault("label","암호화 첨부");if(!(label instanceof String s)||s.isBlank()||s.length()>80)fail(400,"표시명은 1~80자로 입력하세요.");
  var envelope=TransferFormat.object(body.get("envelope"));if(!envelope.keySet().equals(Set.of("format","version","kdf","iterations","salt","iv","ciphertext"))||!"DIMPageEncryptedAttachment".equals(envelope.get("format"))||!Integer.valueOf(1).equals(envelope.get("version"))||!"PBKDF2-SHA256".equals(envelope.get("kdf"))||!Integer.valueOf(600000).equals(envelope.get("iterations")))fail(400,"암호화 첨부 형식을 확인하세요.");
  try{if(Base64.getDecoder().decode(envelope.get("salt").toString()).length!=16||Base64.getDecoder().decode(envelope.get("iv").toString()).length!=12)throw new IllegalArgumentException();String cipher=envelope.get("ciphertext").toString();if(cipher.length()>8*1024*1024||Base64.getDecoder().decode(cipher).length<16)throw new IllegalArgumentException();}catch(RuntimeException e){fail(400,"암호화 첨부 크기/형식을 확인하세요.");}
  String payload=json.writeValueAsString(envelope),digest;
  try{digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException();}
  var existing=db.queryForList("SELECT * FROM dim_attachments WHERE owner_id=? AND id=?",owner,id);
  if(!existing.isEmpty()){var r=existing.getFirst();if(!page.equals(r.get("page_id"))||!digest.equals(r.get("digest"))||!label.equals(r.get("label")))fail(409,"첨부 ID가 이미 사용되었습니다.");return dto(r);}
  if(db.queryForObject("SELECT COUNT(*) FROM dim_attachments WHERE owner_id=? AND page_id=?",Integer.class,owner,page)>=20||db.queryForObject("SELECT COALESCE(SUM(byte_size),0) FROM dim_attachments WHERE owner_id=?",Long.class,owner)+payload.length()>50L*1024*1024)fail(413,"페이지/회원 첨부 한도를 초과했습니다.");
  db.update("INSERT INTO dim_attachments(owner_id,id,page_id,label,envelope,digest,byte_size,created_ms) VALUES(?,?,?,?,?,?,?,?)",owner,id,page,label,payload,digest,payload.length(),clock.millis());return dto(row(owner,id));
 }
 public void delete(String owner,String id,Object digest){var r=row(owner,id);if(!r.get("digest").equals(digest))fail(409,"첨부 버전을 다시 확인하세요.");db.update("DELETE FROM dim_attachments WHERE owner_id=? AND id=? AND digest=?",owner,id,digest);}
 private static void fail(int code,String message){throw new ResponseStatusException(HttpStatus.valueOf(code),message);}
}
