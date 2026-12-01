package com.dimpage;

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
public class ShareService {
 private final JdbcTemplate db;private final PageService pages;private final PageMapper mapper;private final WorkspaceMapper users;private final AuthService auth;private final Clock clock;private final ObjectMapper json=new ObjectMapper();
 public ShareService(JdbcTemplate db,PageService pages,PageMapper mapper,WorkspaceMapper users,AuthService auth,Clock clock){this.db=db;this.pages=pages;this.mapper=mapper;this.users=users;this.auth=auth;this.clock=clock;}
 private void active(String id){if(db.queryForObject("SELECT COUNT(*) FROM dim_users WHERE id=? AND status='ACTIVE' AND verified_at IS NOT NULL",Integer.class,id)!=1)fail(404);}
 public Object owned(String owner,String page){pages.inspect(owner,page);return db.queryForList("SELECT s.id,s.state,u.email,s.created_ms AS createdAt,s.expires_ms AS expiresAt FROM dim_page_shares s JOIN dim_users u ON u.id=s.member_id WHERE s.owner_id=? AND s.page_id=? ORDER BY s.created_ms",owner,page).stream().map(r->Map.of("id",r.get("id"),"state",r.get("state"),"email",r.get("email"),"createdAt",r.get("createdAt"),"expiresAt",r.get("expiresAt"))).toList();}
 public Object invite(String owner,String page,String email){
  pages.inspect(owner,page);active(owner);var member=users.findUser(auth.email(email));if(member==null||!"ACTIVE".equals(member.get("status"))||member.get("verifiedAt")==null||member.get("id").equals(owner))fail(400);
  String target=member.get("id").toString();db.update("DELETE FROM dim_page_shares WHERE owner_id=? AND page_id=? AND member_id=? AND state='PENDING' AND expires_ms<=?",owner,page,target,clock.millis());
  var existing=db.queryForList("SELECT id FROM dim_page_shares WHERE owner_id=? AND page_id=? AND member_id=?",owner,page,target);if(!existing.isEmpty())return Map.of("id",existing.getFirst().get("id"));
  String id=UUID.randomUUID().toString();db.update("INSERT INTO dim_page_shares(id,owner_id,page_id,member_id,state,created_ms,expires_ms) VALUES(?,?,?,?,'PENDING',?,?)",id,owner,page,target,clock.millis(),clock.millis()+7*RetentionService.DAY);auth.audit(owner,"PAGE_SHARE_INVITED");return Map.of("id",id);
 }
 public List<Map<String,Object>> received(String member){active(member);var rows=db.queryForList("SELECT s.id,s.state,s.owner_id,s.page_id,s.expires_ms,u.display_name,p.title FROM dim_page_shares s JOIN dim_users u ON u.id=s.owner_id JOIN dim_pages p ON p.owner_id=s.owner_id AND p.id=s.page_id WHERE s.member_id=? AND u.status='ACTIVE' AND p.deleted_group IS NULL AND (s.state='ACCEPTED' OR s.expires_ms>?) ORDER BY s.created_ms DESC LIMIT 100",member,clock.millis());var result=new ArrayList<Map<String,Object>>();for(var row:rows){var entry=new LinkedHashMap<String,Object>();entry.put("id",row.get("id"));entry.put("state",row.get("state"));entry.put("ownerName",row.get("display_name"));entry.put("expiresAt",row.get("expires_ms"));if("ACCEPTED".equals(row.get("state")))entry.put("title",row.get("title"));result.add(entry);}return result;}
 private Map<String,Object> permission(String member,String id,boolean accepted){
  active(member);var rows=db.queryForList("SELECT owner_id,page_id,state,expires_ms FROM dim_page_shares WHERE id=? AND member_id=?",PageContent.id(id),member);if(rows.isEmpty())fail(404);var row=rows.getFirst();String owner=row.get("owner_id").toString();
  // Serialize permission edits and page writes on the owner's workspace, then recheck the grant.
  if(mapper.lockWorkspace(owner)==null)fail(404);active(owner);rows=db.queryForList("SELECT owner_id,page_id,state,expires_ms FROM dim_page_shares WHERE id=? AND member_id=?",id,member);if(rows.isEmpty())fail(404);row=rows.getFirst();pages.inspect(owner,row.get("page_id").toString());
  if(accepted&&!"ACCEPTED".equals(row.get("state")))fail(404);if(!"ACCEPTED".equals(row.get("state"))&&((Number)row.get("expires_ms")).longValue()<=clock.millis())fail(410);return row;
 }
 public Object accept(String member,String id){permission(member,id,false);db.update("UPDATE dim_page_shares SET state='ACCEPTED' WHERE id=? AND member_id=?",id,member);auth.audit(member,"PAGE_SHARE_ACCEPTED");return Map.of("accepted",true);}
 @SuppressWarnings("unchecked") private Object clean(Object content){if(content==null)return null;var root=TransferFormat.object(json.readValue(json.writeValueAsString(content),Map.class));var queue=new ArrayDeque<Map<String,Object>>();queue.add(root);while(!queue.isEmpty()){var node=queue.removeFirst();if(node.get("marks") instanceof List<?> marks)node.put("marks",marks.stream().filter(m->!(m instanceof Map<?,?> mark&&"link".equals(mark.get("type"))&&mark.get("attrs") instanceof Map<?,?> a&&Objects.toString(a.get("href"),"").startsWith("/?page="))).toList());if(node.get("content") instanceof List<?> children)for(Object c:children)queue.add((Map<String,Object>)c);}return root;}
 private Map<String,Object> publicPage(Map<String,Object> page){var result=new LinkedHashMap<String,Object>();for(String k:List.of("title","revision","updated"))result.put(k,page.get(k));result.put("body",Objects.toString(page.get("body"),"").replaceAll("\\[([^\\]]*)\\]\\(/\\?page=[^)]*\\)","$1"));result.put("content",clean(page.get("content")));return result;}
 public Object read(String member,String id){var grant=permission(member,id,true);return publicPage(pages.inspect(grant.get("owner_id").toString(),grant.get("page_id").toString()));}
 public Object edit(String member,String id,Map<String,Object> body){var grant=permission(member,id,true);if(body.keySet().stream().anyMatch(k->!Set.of("revision","title","body","content").contains(k)))fail(400);if(body.containsKey("content")&&!Objects.equals(body.get("content"),clean(body.get("content"))))fail(400);var result=pages.patch(grant.get("owner_id").toString(),grant.get("page_id").toString(),body);auth.audit(member,"PAGE_SHARED_EDIT");return publicPage(result);}
 public void revoke(String actor,String id){var rows=db.queryForList("SELECT owner_id,page_id,member_id FROM dim_page_shares WHERE id=?",PageContent.id(id));if(rows.isEmpty())fail(404);var grant=rows.getFirst();if(!actor.equals(grant.get("owner_id"))&&!actor.equals(grant.get("member_id")))fail(404);mapper.lockWorkspace(grant.get("owner_id").toString());db.update("DELETE FROM dim_page_shares WHERE id=?",id);auth.audit(actor,"PAGE_SHARE_REVOKED");}
 private static void fail(int code){throw new ResponseStatusException(HttpStatus.valueOf(code),switch(code){case 400->"인증된 초대 대상과 공유 입력을 확인하세요.";case 410->"초대가 만료되었습니다. 재초대를 요청하세요.";default->"공유 페이지를 찾을 수 없습니다.";});}
}
