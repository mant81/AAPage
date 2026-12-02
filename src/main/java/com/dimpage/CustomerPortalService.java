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
public class CustomerPortalService {
 private static final Set<String> STATUSES=Set.of("RECEIVED","IN_PROGRESS","NEEDS_CONFIRMATION","COMPLETED");
 private final JdbcTemplate db; private final WorkspaceMapper users; private final AuthService auth; private final Clock clock;
 private final ObjectMapper json=new ObjectMapper();
 public CustomerPortalService(JdbcTemplate db,WorkspaceMapper users,AuthService auth,Clock clock){this.db=db;this.users=users;this.auth=auth;this.clock=clock;}
 private void active(String id,boolean lock){
  var rows=db.queryForList("SELECT id FROM dim_users WHERE id=? AND status='ACTIVE' AND verified_at IS NOT NULL"+(lock?" FOR UPDATE":""),id);
  if(rows.isEmpty())fail(404);
 }
 private Map<String,Object> portal(String actor,String id,boolean ownerOnly,boolean accepted){
  var rows=db.queryForList("SELECT * FROM dim_customer_portals WHERE id=?",PageContent.id(id));if(rows.isEmpty())fail(404);
  String owner=rows.getFirst().get("owner_id").toString();
  for(String account:new TreeSet<>(List.of(owner,actor)))active(account,true);
  rows=db.queryForList("SELECT * FROM dim_customer_portals WHERE id=? FOR UPDATE",id);if(rows.isEmpty())fail(404);
  var p=rows.getFirst();if(actor.equals(owner))return p;if(ownerOnly)fail(404);
  var members=db.queryForList("SELECT state,expires_ms FROM dim_portal_members WHERE portal_id=? AND owner_id=? AND member_id=?",id,owner,actor);
  if(members.isEmpty()){
   if(!accepted&&db.queryForObject("SELECT COUNT(*) FROM dim_portal_email_invites i JOIN dim_users u ON u.email=i.email WHERE i.portal_id=? AND i.owner_id=? AND u.id=? AND i.expires_ms>?",Integer.class,id,owner,actor,clock.millis())>0)return p;
   fail(404);
  }var m=members.getFirst();
  if(!"ACCEPTED".equals(m.get("state"))&&(accepted||((Number)m.get("expires_ms")).longValue()<=clock.millis()))fail(404);
  return p;
 }
 private Map<String,Object> summary(Map<String,Object> p,String actor){return Map.of("id",p.get("id"),"name",p.get("name"),"owner",actor.equals(p.get("owner_id")));}
 public Object list(String actor){
  active(actor,true);var result=new ArrayList<Map<String,Object>>();
  for(var p:db.queryForList("SELECT * FROM dim_customer_portals WHERE owner_id=? ORDER BY created_ms DESC",actor)){var entry=new LinkedHashMap<>(summary(p,actor));entry.put("state","OWNER");result.add(entry);}
  for(var p:db.queryForList("SELECT p.*,m.state FROM dim_portal_members m JOIN dim_customer_portals p ON p.id=m.portal_id AND p.owner_id=m.owner_id JOIN dim_users u ON u.id=p.owner_id WHERE m.member_id=? AND u.status='ACTIVE' AND u.verified_at IS NOT NULL AND (m.state='ACCEPTED' OR m.expires_ms>?) ORDER BY p.created_ms DESC",actor,clock.millis())){var entry=new LinkedHashMap<>(summary(p,actor));entry.put("state",p.get("state"));result.add(entry);}
  for(var p:db.queryForList("SELECT p.* FROM dim_portal_email_invites i JOIN dim_customer_portals p ON p.id=i.portal_id AND p.owner_id=i.owner_id JOIN dim_users u ON u.email=i.email JOIN dim_users o ON o.id=p.owner_id WHERE u.id=? AND o.status='ACTIVE' AND i.expires_ms>? AND NOT EXISTS(SELECT 1 FROM dim_portal_members m WHERE m.portal_id=i.portal_id AND m.member_id=u.id)",actor,clock.millis())){var entry=new LinkedHashMap<>(summary(p,actor));entry.put("state","PENDING");result.add(entry);}
  return result;
 }
 public Object create(String actor,Map<String,Object> body){
  keys(body,Set.of("projectId"));active(actor,true);String project=text(body,"projectId",80);
  var workspace=users.load(actor);if(workspace==null)fail(404);
  var payload=json.readValue(workspace.get("payload").toString(),Map.class);Object raw=payload.get("projects");String name=null;
  if(raw instanceof List<?> projects)for(Object item:projects)if(item instanceof Map<?,?> p&&project.equals(p.get("id")))name=Objects.toString(p.get("name"),"").strip();
  if(name==null||name.isBlank()||name.length()>200)fail(404);
  var existing=db.queryForList("SELECT * FROM dim_customer_portals WHERE owner_id=? AND project_id=?",actor,project);if(!existing.isEmpty())return summary(existing.getFirst(),actor);
  if(db.queryForObject("SELECT COUNT(*) FROM dim_customer_portals WHERE owner_id=?",Integer.class,actor)>=100)fail(409);
  String id=UUID.randomUUID().toString();db.update("INSERT INTO dim_customer_portals(id,owner_id,project_id,name,created_ms) VALUES(?,?,?,?,?)",id,actor,project,name,clock.millis());auth.audit(actor,"CUSTOMER_PORTAL_CREATED");return summary(portal(actor,id,true,true),actor);
 }
 public Object read(String actor,String id){return summary(portal(actor,id,false,true),actor);}
 public Object members(String actor,String id){
  portal(actor,id,true,true);var result=new ArrayList<Map<String,Object>>();
  for(var m:db.queryForList("SELECT m.*,u.email,u.display_name FROM dim_portal_members m JOIN dim_users u ON u.id=m.member_id WHERE m.portal_id=? AND m.owner_id=? ORDER BY m.created_ms",id,actor))result.add(Map.of("id",m.get("id"),"state",m.get("state"),"name",m.get("display_name"),"email",m.get("email"),"expiresAt",m.get("expires_ms"),"registrationRequired",false));
  for(var m:db.queryForList("SELECT * FROM dim_portal_email_invites WHERE portal_id=? AND owner_id=? ORDER BY created_ms",id,actor))result.add(Map.of("id",m.get("id"),"state","PENDING","email",m.get("email"),"expiresAt",m.get("expires_ms"),"registrationRequired",true));
  return result;
 }
 public Object invite(String actor,String id,Map<String,Object> body){
  keys(body,Set.of("email"));portal(actor,id,true,true);String email=auth.email(text(body,"email",254));var member=users.findUser(email);
  if(member!=null&&(!"ACTIVE".equals(member.get("status"))||actor.equals(member.get("id"))))fail(400);
  if(member==null||member.get("verifiedAt")==null){
   db.update("DELETE FROM dim_portal_email_invites WHERE portal_id=? AND owner_id=? AND email=? AND expires_ms<=?",id,actor,email,clock.millis());
   var old=db.queryForList("SELECT id FROM dim_portal_email_invites WHERE portal_id=? AND owner_id=? AND email=?",id,actor,email);if(!old.isEmpty())return Map.of("id",old.getFirst().get("id"),"email",email,"registrationRequired",true);
   String invite=UUID.randomUUID().toString();db.update("INSERT INTO dim_portal_email_invites(id,owner_id,portal_id,email,created_ms,expires_ms) VALUES(?,?,?,?,?,?)",invite,actor,id,email,clock.millis(),clock.millis()+7*RetentionService.DAY);auth.audit(actor,"CUSTOMER_PORTAL_INVITED");return Map.of("id",invite,"email",email,"registrationRequired",true);
  }
  String target=member.get("id").toString();active(target,false);
  db.update("DELETE FROM dim_portal_email_invites WHERE portal_id=? AND owner_id=? AND email=?",id,actor,email);
  db.update("DELETE FROM dim_portal_members WHERE portal_id=? AND owner_id=? AND member_id=? AND state='PENDING' AND expires_ms<=?",id,actor,target,clock.millis());
  var old=db.queryForList("SELECT id FROM dim_portal_members WHERE portal_id=? AND owner_id=? AND member_id=?",id,actor,target);if(!old.isEmpty())return Map.of("id",old.getFirst().get("id"),"email",email,"registrationRequired",false);
  String membership=UUID.randomUUID().toString();db.update("INSERT INTO dim_portal_members(id,owner_id,portal_id,member_id,state,created_ms,expires_ms) VALUES(?,?,?,?,'PENDING',?,?)",membership,actor,id,target,clock.millis(),clock.millis()+7*RetentionService.DAY);auth.audit(actor,"CUSTOMER_PORTAL_INVITED");return Map.of("id",membership,"email",email,"registrationRequired",false);
 }
 public Object bulkInvite(String actor,String id,Map<String,Object> body){
  portal(actor,id,true,true);keys(body,Set.of("emails"));if(!(body.get("emails") instanceof List<?> list)||list.isEmpty()||list.size()>50)fail(400);
  var emails=new LinkedHashSet<String>();for(Object value:(List<?>)body.get("emails")){if(!(value instanceof String))fail(400);emails.add(auth.email((String)value));}
  var result=new ArrayList<Object>();for(String email:emails)result.add(invite(actor,id,Map.of("email",email)));
  return Map.of("invited",result.size(),"duplicates",((List<?>)body.get("emails")).size()-result.size(),"items",result);
 }
 public Object accept(String actor,String id){
  var p=portal(actor,id,false,false);if(actor.equals(p.get("owner_id")))fail(400);
  if(db.queryForObject("SELECT COUNT(*) FROM dim_portal_members WHERE portal_id=? AND owner_id=? AND member_id=?",Integer.class,id,p.get("owner_id"),actor)==0){
   var invite=db.queryForMap("SELECT i.* FROM dim_portal_email_invites i JOIN dim_users u ON u.email=i.email WHERE i.portal_id=? AND i.owner_id=? AND u.id=? AND i.expires_ms>?",id,p.get("owner_id"),actor,clock.millis());
   db.update("INSERT INTO dim_portal_members(id,owner_id,portal_id,member_id,state,created_ms,expires_ms) VALUES(?,?,?,?,'ACCEPTED',?,?)",invite.get("id"),p.get("owner_id"),id,actor,clock.millis(),invite.get("expires_ms"));
   db.update("DELETE FROM dim_portal_email_invites WHERE id=?",invite.get("id"));
  }
  db.update("UPDATE dim_portal_members SET state='ACCEPTED' WHERE portal_id=? AND owner_id=? AND member_id=?",id,p.get("owner_id"),actor);
  auth.audit(actor,"CUSTOMER_PORTAL_ACCEPTED");return Map.of("accepted",true);
 }
 public void revoke(String actor,String id,String member){portal(actor,id,true,true);String grant=PageContent.id(member);int count=db.update("DELETE FROM dim_portal_members WHERE id=? AND portal_id=? AND owner_id=?",grant,id,actor);count+=db.update("DELETE FROM dim_portal_email_invites WHERE id=? AND portal_id=? AND owner_id=?",grant,id,actor);if(count==0)fail(404);auth.audit(actor,"CUSTOMER_PORTAL_REVOKED");}
 private Map<String,Object> qaView(Map<String,Object> row,boolean detail,boolean owned,String actor){var result=new LinkedHashMap<String,Object>();for(String field:List.of("id","title","kind","status","revision"))result.put(field,row.get(field));result.put("number","QA-"+String.format(Locale.ROOT,"%06d",((Number)row.get("sequence_no")).longValue()));result.put("createdAt",row.get("created_ms"));result.put("updatedAt",row.get("updated_ms"));if(detail)result.put("details",row.get("details"));result.put("mine",actor.equals(row.get("reporter_id")));if(owned)result.put("requester",Map.of("id",row.get("reporter_id"),"name",row.get("reporter_name"),"email",row.get("reporter_email")));return result;}
 public Object qas(String actor,String id,String search,String status,long before){return qas(actor,id,search,status,before,"");}
 public Object qas(String actor,String id,String search,String status,long before,String reporter){
  var p=portal(actor,id,false,true);if(search==null||search.length()>200||before<0||(!status.isEmpty()&&!STATUSES.contains(status)))fail(400);
  if(!reporter.isEmpty()){if(!actor.equals(p.get("owner_id")))fail(404);PageContent.id(reporter);}
  String query=search.strip().toLowerCase(Locale.ROOT),pattern="%"+query.replace("!","!!").replace("%","!%").replace("_","!_")+"%";long number=-1;
  if(query.matches("(?:qa-)?[0-9]{1,18}"))try{number=Long.parseLong(query.replace("qa-",""));}catch(NumberFormatException ignored){}
  var rows=db.queryForList("SELECT q.*,u.display_name AS reporter_name,u.email AS reporter_email FROM dim_portal_qas q JOIN dim_users u ON u.id=q.reporter_id WHERE portal_id=? AND owner_id=? AND (?='' OR LOWER(q.title) LIKE ? ESCAPE '!' OR sequence_no=?) AND (?='' OR q.status=?) AND (?=0 OR sequence_no<?) AND (?='' OR q.reporter_id=?) ORDER BY sequence_no DESC LIMIT 51",id,p.get("owner_id"),query,pattern,number,status,status,before,before,reporter,reporter);
  var counts=new LinkedHashMap<String,Long>();long total=0;for(String state:List.of("RECEIVED","IN_PROGRESS","NEEDS_CONFIRMATION","COMPLETED")){long count=db.queryForObject("SELECT COUNT(*) FROM dim_portal_qas WHERE portal_id=? AND owner_id=? AND status=?",Long.class,id,p.get("owner_id"),state);counts.put(state,count);total+=count;}counts.put("TOTAL",total);
  var visible=rows.stream().limit(50).map(r->qaView(r,false,actor.equals(p.get("owner_id")),actor)).toList();long next=rows.size()>50?((Number)rows.get(49).get("sequence_no")).longValue():0;
  return Map.of("items",visible,"counts",counts,"next",next);
 }
 public Object submit(String actor,String id,Map<String,Object> body){
  keys(body,Set.of("title","details","kind"));var p=portal(actor,id,false,true);String title=text(body,"title",200),details=text(body,"details",10000),kind=text(body,"kind",20);if(!Set.of("BUG","IMPROVEMENT","OTHER").contains(kind))fail(400);
  long number=((Number)p.get("next_number")).longValue();if(number>10000)fail(409);String qa=UUID.randomUUID().toString();long now=clock.millis();
  db.update("UPDATE dim_customer_portals SET next_number=next_number+1 WHERE id=? AND owner_id=?",id,p.get("owner_id"));
  db.update("INSERT INTO dim_portal_qas(id,owner_id,portal_id,reporter_id,sequence_no,title,details,kind,status,revision,created_ms,updated_ms) VALUES(?,?,?,?,?,?,?,?,'RECEIVED',1,?,?)",qa,p.get("owner_id"),id,actor,number,title,details,kind,now,now);auth.audit(actor,"CUSTOMER_QA_SUBMITTED");return qa(actor,id,qa);
 }
 public Map<String,Object> qa(String actor,String id,String qa){var p=portal(actor,id,false,true);var rows=db.queryForList("SELECT q.*,u.display_name AS reporter_name,u.email AS reporter_email FROM dim_portal_qas q JOIN dim_users u ON u.id=q.reporter_id WHERE q.id=? AND portal_id=? AND owner_id=?",PageContent.id(qa),id,p.get("owner_id"));if(rows.isEmpty())fail(404);return qaView(rows.getFirst(),true,actor.equals(p.get("owner_id")),actor);}
 public Object update(String actor,String id,String qa,Map<String,Object> body){
  portal(actor,id,true,true);keys(body,Set.of("status","revision"));String status=text(body,"status",24);Object value=body.get("revision");if(!STATUSES.contains(status)||!(value instanceof Number n)||n.longValue()<1||n.doubleValue()!=n.longValue())fail(400);
  qa(actor,id,qa);if(db.update("UPDATE dim_portal_qas SET status=?,revision=revision+1,updated_ms=? WHERE id=? AND portal_id=? AND owner_id=? AND revision=?",status,clock.millis(),qa,id,actor,((Number)value).longValue())!=1)fail(409);auth.audit(actor,"CUSTOMER_QA_STATUS_CHANGED");return qa(actor,id,qa);
 }
 public Object stats(String actor,String id,String fromValue,String toValue){
  portal(actor,id,true,true);var zone=java.time.ZoneId.of("Asia/Seoul");java.time.LocalDate from,to;
  try{to=toValue.isEmpty()?java.time.LocalDate.now(clock.withZone(zone)):java.time.LocalDate.parse(toValue);from=fromValue.isEmpty()?to.minusDays(29):java.time.LocalDate.parse(fromValue);if(from.getYear()<1900||to.getYear()>9999||from.isAfter(to)||java.time.temporal.ChronoUnit.DAYS.between(from,to)>365)throw new IllegalArgumentException();}catch(RuntimeException e){fail(400);return null;}
  long start=from.atStartOfDay(zone).toInstant().toEpochMilli(),end=to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
  var rows=db.queryForList("SELECT q.reporter_id,q.status,q.kind,q.created_ms,u.display_name,u.email FROM dim_portal_qas q JOIN dim_users u ON u.id=q.reporter_id WHERE q.portal_id=? AND q.owner_id=? AND q.created_ms>=? AND q.created_ms<? ORDER BY q.created_ms,q.id",id,actor,start,end);
  var statuses=zero(STATUSES);var kinds=zero(Set.of("BUG","IMPROVEMENT","OTHER"));var requesters=new LinkedHashMap<String,Map<String,Object>>();var days=new LinkedHashMap<String,Long>();for(var day=from;!day.isAfter(to);day=day.plusDays(1))days.put(day.toString(),0L);
  for(var row:rows){String person=row.get("reporter_id").toString(),status=row.get("status").toString(),kind=row.get("kind").toString();statuses.merge(status,1L,Long::sum);kinds.merge(kind,1L,Long::sum);String day=java.time.Instant.ofEpochMilli(((Number)row.get("created_ms")).longValue()).atZone(zone).toLocalDate().toString();days.merge(day,1L,Long::sum);
   var entry=requesters.computeIfAbsent(person,k->{var value=new LinkedHashMap<String,Object>();value.put("id",person);value.put("name",row.get("display_name"));value.put("email",row.get("email"));value.put("total",0L);value.put("byStatus",zero(STATUSES));value.put("byKind",zero(Set.of("BUG","IMPROVEMENT","OTHER")));return value;});entry.put("total",((Number)entry.get("total")).longValue()+1);increment(entry.get("byStatus"),status);increment(entry.get("byKind"),kind);
  }
  return Map.of("from",from.toString(),"to",to.toString(),"timezone","Asia/Seoul","total",rows.size(),"byStatus",statuses,"byKind",kinds,"requesters",requesters.values().stream().toList(),"days",days);
 }
 private static Map<String,Long> zero(Set<String> keys){var result=new TreeMap<String,Long>();keys.forEach(key->result.put(key,0L));return result;}
 @SuppressWarnings("unchecked") private static void increment(Object value,String key){((Map<String,Long>)value).merge(key,1L,Long::sum);}
 private static void keys(Map<String,Object> body,Set<String> allowed){if(body.keySet().stream().anyMatch(k->!allowed.contains(k)))fail(400);}
 private static String text(Map<String,Object> body,String key,int max){Object value=body.get(key);if(!(value instanceof String s)||s.strip().isEmpty()||s.length()>max)fail(400);return value.toString().strip();}
 private static void fail(int status){throw new ResponseStatusException(HttpStatus.valueOf(status),switch(status){case 400->"입력값과 인증된 초대 대상을 확인하세요.";case 409->"현재 상태가 변경되었거나 처리 한도에 도달했습니다. 다시 확인하세요.";default->"고객 QA 포털을 찾을 수 없습니다.";});}
}
