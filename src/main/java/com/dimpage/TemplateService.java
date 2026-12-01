package com.dimpage;

import java.nio.charset.StandardCharsets;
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
public class TemplateService {
 private final JdbcTemplate db; private final PageService pages; private final Clock clock; private final ObjectMapper json=new ObjectMapper();
 public TemplateService(JdbcTemplate db,PageService pages,Clock clock){this.db=db;this.pages=pages;this.clock=clock;}
 private static Map<String,Object> text(String type,String value){var n=new LinkedHashMap<String,Object>();n.put("type",type);n.put("content",List.of(Map.of("type","text","text",value)));if(type.equals("heading"))n.put("attrs",Map.of("level",2));return n;}
 private Map<String,Object> builtin(String id,String title,List<Map<String,Object>> blocks){return Map.of("id",id,"name",title,"description","DIMPage 기본 템플릿","title",title,"body","","content",Map.of("type","doc","content",blocks),"tags",List.of(),"revision",1,"builtin",true);}
 private List<Map<String,Object>> builtins(){return List.of(
  builtin("builtin-meeting","회의록",List.of(text("heading","회의 정보"),text("paragraph","일시 · 참석자 · 주제"),text("heading","논의 내용"),text("paragraph","결정 사항을 기록하세요."),text("heading","후속 업무"),Map.of("type","taskList","content",List.of(Map.of("type","taskItem","attrs",Map.of("checked",false),"content",List.of(text("paragraph","담당자와 기한 확인"))))))),
  builtin("builtin-project","프로젝트 계획",List.of(text("heading","목표"),text("paragraph","달성할 결과와 성공 기준"),text("heading","범위와 일정"),text("paragraph","작업 범위 · 담당자 · 주요 일정"),text("heading","위험과 대응"),text("paragraph","예상 위험과 대응 계획"))),
  builtin("builtin-daily","일일 노트",List.of(text("heading","오늘의 목표"),text("paragraph","집중할 일"),text("heading","기록"),text("paragraph","배운 점과 메모"),text("heading","내일 할 일"),text("paragraph","이어갈 작업"))));}
 private Map<String,Object> view(Map<String,Object> row){var value=new LinkedHashMap<String,Object>(TransferFormat.object(json.readValue(row.get("template_json").toString(),Map.class)));value.put("id",row.get("id"));value.put("revision",((Number)row.get("revision")).longValue());value.put("updatedAt",row.get("updated_ms"));value.put("builtin",false);return value;}
 public List<Map<String,Object>> list(String owner){pages.snapshot(owner);var result=new ArrayList<>(builtins());for(var row:db.queryForList("SELECT * FROM dim_templates WHERE owner_id=? ORDER BY updated_ms DESC,id",owner))result.add(view(row));return result;}
 private Map<String,Object> get(String owner,String id){PageContent.id(id);for(var b:builtins())if(b.get("id").equals(id))return b;var rows=db.queryForList("SELECT * FROM dim_templates WHERE owner_id=? AND id=?",owner,id);if(rows.isEmpty())fail(404,"템플릿을 찾을 수 없습니다.");return view(rows.getFirst());}
 private String string(Object raw,int max){if(!(raw instanceof String s)||s.isBlank()||s.length()>max)fail(400,"템플릿 입력을 확인하세요.");return raw.toString().strip();}
 @SuppressWarnings("unchecked") private Object cleanContent(Object raw,String page){
  if(raw==null)return null;var root=TransferFormat.object(json.readValue(json.writeValueAsString(raw),Map.class));
  var pending=new ArrayDeque<Map<String,Object>>();pending.add(root);int index=0;
  while(!pending.isEmpty()){
   var node=pending.removeFirst();
   if(node.get("attrs") instanceof Map<?,?> attrs){var clean=new LinkedHashMap<>((Map<String,Object>)attrs);clean.remove("itemId");if("taskItem".equals(node.get("type"))){clean.put("checked",false);if(page!=null)clean.put("itemId",UUID.nameUUIDFromBytes((page+":"+index++).getBytes(StandardCharsets.UTF_8)).toString());}node.put("attrs",clean);}
   if(node.get("marks") instanceof List<?> marks)node.put("marks",marks.stream().filter(m->!(m instanceof Map<?,?> mark&&"link".equals(mark.get("type"))&&mark.get("attrs") instanceof Map<?,?> a&&Objects.toString(a.get("href"),"").startsWith("/?page="))).toList());
   if(node.get("content") instanceof List<?> children)for(Object c:children)pending.add((Map<String,Object>)c);
  }
  return root;
 }
 private String plain(Object root){if(root==null)return "";var out=new StringBuilder();var todo=new ArrayDeque<Object>();todo.add(root);while(!todo.isEmpty()){if(!(todo.removeFirst() instanceof Map<?,?> node))continue;if(node.get("text") instanceof String s)out.append(s).append(' ');if(node.get("content") instanceof List<?> c)for(int i=c.size()-1;i>=0;i--)todo.addFirst(c.get(i));}return out.toString().strip();}
 private Map<String,Object> source(String owner,Map<String,Object> body){
  var page=pages.read(owner,PageContent.id(body.get("page")));String name=string(body.get("name"),200);Object desc=body.getOrDefault("description","");if(!(desc instanceof String)||desc.toString().length()>1000)fail(400,"설명은 1000자 이내로 입력하세요.");
  Object content=cleanContent(page.get("content"),null);var result=new LinkedHashMap<String,Object>();result.put("name",name);result.put("description",desc);result.put("title",page.get("title"));result.put("content",content);result.put("body",content==null?Objects.toString(page.get("body"),"").replaceAll("\\[([^\\]]*)\\]\\(/\\?page=[^)]*\\)","$1"):plain(content));result.put("tags",page.getOrDefault("tags",List.of()));return result;
 }
 public Map<String,Object> save(String owner,String id,Map<String,Object> body){
  pages.snapshot(owner);PageContent.id(id);if(id.startsWith("builtin-"))fail(409,"기본 템플릿은 수정할 수 없습니다.");
  var rows=db.queryForList("SELECT * FROM dim_templates WHERE owner_id=? AND id=?",owner,id);var value=source(owner,body);long now=clock.millis();
  if(rows.isEmpty()){
   if(body.containsKey("revision"))fail(404,"템플릿을 찾을 수 없습니다.");
   if(db.queryForObject("SELECT COUNT(*) FROM dim_templates WHERE owner_id=?",Integer.class,owner)>=100)fail(409,"개인 템플릿은 100개까지 저장할 수 있습니다.");
   db.update("INSERT INTO dim_templates(owner_id,id,revision,template_json,updated_ms) VALUES(?,?,1,?,?)",owner,id,json.writeValueAsString(value),now);
  }else{long expected=PageContent.revision(body.get("revision"));if(db.update("UPDATE dim_templates SET revision=revision+1,template_json=?,updated_ms=? WHERE owner_id=? AND id=? AND revision=?",json.writeValueAsString(value),now,owner,id,expected)!=1)fail(409,"다른 창에서 템플릿을 변경했습니다.");}
  return get(owner,id);
 }
 public void delete(String owner,String id,Object revision){pages.snapshot(owner);if(id.startsWith("builtin-"))fail(409,"기본 템플릿은 삭제할 수 없습니다.");get(owner,id);if(db.update("DELETE FROM dim_templates WHERE owner_id=? AND id=? AND revision=?",owner,id,PageContent.revision(revision))!=1)fail(409,"다른 창에서 템플릿을 변경했습니다.");}
 public Map<String,Object> instantiate(String owner,String id,Map<String,Object> body){
  var template=get(owner,id);if(((Number)template.get("revision")).longValue()!=PageContent.revision(body.get("revision")))fail(409,"템플릿이 변경되었습니다. 다시 선택하세요.");
  String page=PageContent.id(body.get("id"));var value=new LinkedHashMap<String,Object>();value.put("id",page);value.put("space",body.get("space"));value.put("parent",body.get("parent"));value.put("title",template.get("title"));value.put("content",cleanContent(template.get("content"),page));value.put("body",template.get("body"));value.put("tags",template.get("tags"));return pages.create(owner,value);
 }
 private static void fail(int status,String message){throw new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
