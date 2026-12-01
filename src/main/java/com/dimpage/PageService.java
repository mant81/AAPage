package com.dimpage;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class PageService {
    private final PageMapper pages;
    private final ReminderEngine reminders;
    private final ObjectMapper json=new ObjectMapper();
    private static final Set<String> CANONICAL=Set.of("pages","spaces","trash","recentPages","protocolVersion","taskProtocol","calendarProtocol","notificationProtocol");
    public PageService(PageMapper pages,ReminderEngine reminders) {this.pages=pages;this.reminders=reminders;}

    @SuppressWarnings("unchecked")
    private Map<String,Object> parse(Object text) {return json.readValue(text.toString(),Map.class);}
    @SuppressWarnings("unchecked")
    private List<Map<String,Object>> list(Object value) {
        if(value==null)return new ArrayList<>();
        if(!(value instanceof List<?> raw))PageContent.bad();
        var result=new ArrayList<Map<String,Object>>();
        for(Object item:(List<?>)value) {
            if(!(item instanceof Map<?,?>))PageContent.bad();
            result.add(new LinkedHashMap<>((Map<String,Object>)item));
        }
        return result;
    }
    private Map<String,Object> ensure(String owner) {
        var workspace=pages.lockWorkspace(owner);
        if(workspace==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(((Number)workspace.get("protocol")).intValue()==1) {
            migrate(owner,parse(workspace.get("payload")));
            workspace=pages.lockWorkspace(owner);
        }
        return workspace;
    }

    private void migrate(String owner,Map<String,Object> legacy) {
        var spaces=list(legacy.get("spaces"));
        if(spaces.isEmpty())spaces.add(new LinkedHashMap<>(Map.of("id",UUID.randomUUID().toString(),"name","내 스페이스","color","purple")));
        Set<String> spaceIds=new HashSet<>();
        for(int i=0;i<spaces.size();i++) {
            var space=normalizeSpace(spaces.get(i),i);
            if(!spaceIds.add(space.get("id").toString()))PageContent.bad();
            insertSpace(owner,space);
        }
        var imported=new LinkedHashMap<String,Map<String,Object>>();
        for(var page:list(legacy.get("pages")))importPage(page,null,imported,spaceIds);
        var trash=list(legacy.get("trash"));
        for(var group:trash) {
            String id=group.get("id") instanceof String?PageContent.id(group.get("id")):UUID.randomUUID().toString();
            group.put("id",id);group.put("kind","pages");
            var deleted=list(group.remove("pages"));
            if(!deleted.isEmpty())group.put("title",deleted.getFirst().getOrDefault("title","삭제된 페이지"));
            for(var page:deleted)importPage(page,id,imported,spaceIds);
        }
        // Resolve arbitrary legacy ordering without a recursion-depth restriction.
        var remaining=new LinkedHashMap<>(imported);
        var inserted=new HashSet<String>();
        while(!remaining.isEmpty()) {
            boolean progress=false;
            var iterator=remaining.entrySet().iterator();
            while(iterator.hasNext()) {
                var entry=iterator.next();var p=entry.getValue();
                String parent=(String)p.get("parent");
                if(parent!=null&&!inserted.contains(parent))continue;
                if(parent!=null&&!Objects.equals(imported.get(parent).get("space"),p.get("space")))PageContent.bad();
                var oldHistory=list(p.remove("history"));
                long revision=1;
                for(var old:oldHistory) {
                    Map<String,Object> snapshot=new LinkedHashMap<>(p);
                    for(String field:List.of("title","body","content"))if(old.containsKey(field))snapshot.put(field,old.get(field));
                    snapshot=normalizePage(snapshot);
                    snapshot.put("revision",revision++);
                    snapshot.put("updated",time(old.get("time")));
                    old.clear();old.putAll(snapshot);
                }
                p.put("revision",revision);
                insertPage(owner,p,false);
                for(var old:oldHistory)pages.history(database(owner,old,0));
                pages.history(database(owner,p,0));
                inserted.add(entry.getKey());iterator.remove();progress=true;
            }
            if(!progress)throw new ResponseStatusException(HttpStatus.CONFLICT,"기존 페이지 관계를 확인해야 합니다. 원본 데이터를 보존했습니다.");
        }
        var meta=new LinkedHashMap<>(legacy);
        meta.remove("pages");meta.remove("spaces");meta.remove("recentPages");
        meta.put("trash",trash);meta.putIfAbsent("schemaVersion",1);
        pages.cutover(owner,json.writeValueAsString(meta));
    }

    private void importPage(Map<String,Object> source,String group,Map<String,Map<String,Object>> imported,Set<String> spaces) {
        if(!source.containsKey("position"))source.put("position",imported.size());
        var page=normalizePage(source);
        if(!spaces.contains(page.get("space"))||imported.put(page.get("id").toString(),page)!=null)PageContent.bad();
        page.put("group",group);
        page.put("history",source.getOrDefault("history",List.of()));
    }

    public Map<String,Object> snapshot(String owner) {
        var workspace=ensure(owner);
        var data=project(owner,parse(workspace.get("payload")));
        return Map.of("revision",workspace.get("revision"),"protocolVersion",2,"data",data);
    }

    private Map<String,Object> project(String owner,Map<String,Object> meta) {
        var rows=pages.pages(owner);
        var active=new ArrayList<Map<String,Object>>();
        for(var row:rows)if(row.get("group")==null)active.add(view(row));
        meta.put("pages",active);
        meta.put("spaces",pages.spaces(owner).stream().filter(s->s.get("group")==null).map(this::spaceView).toList());
        var trash=list(meta.get("trash"));
        for(var group:trash)group.put("pages",rows.stream().filter(p->Objects.equals(p.get("group"),group.get("id"))).map(this::view).toList());
        meta.put("trash",trash);meta.put("recentPages",pages.recent(owner));
        if(Integer.valueOf(2).equals(meta.get("notificationProtocol")))meta.put("notifications",reminders.notifications(owner));
        return meta;
    }

    public Map<String,Long> saveMetadata(String owner,long expected,Map<String,Object> incoming) {
        var workspace=ensure(owner);
        if(incoming.keySet().stream().anyMatch(CANONICAL::contains))conflict("페이지·스페이스는 개별 API로 저장하세요.");
        if(((Number)workspace.get("revision")).longValue()!=expected)conflict("다른 창의 메타데이터 변경을 먼저 불러오세요.");
        var meta=parse(workspace.get("payload"));
        if(Integer.valueOf(2).equals(meta.get("taskProtocol"))&&incoming.containsKey("tasks"))conflict("업무는 개별 API로 저장하세요.");
        if(Integer.valueOf(2).equals(meta.get("calendarProtocol"))&&(incoming.containsKey("events")||incoming.containsKey("notifications")))conflict("일정·알림은 개별 API로 저장하세요.");
        for(String collection:List.of("tasks","events"))if(incoming.containsKey(collection))
            for(var item:list(incoming.get(collection))){PageContent.id(item.get("id"));activePage(owner,PageContent.id(item.get("page")));}
        meta.putAll(incoming);
        VaultEnvelope.validate(meta.get("vault"));
        writeMeta(owner,meta);
        return Map.of("revision",expected+1);
    }

    private void writeMeta(String owner,Map<String,Object> meta) {
        var workspace=pages.lockWorkspace(owner);
        Map<String,Object> clean=new LinkedHashMap<>(meta);
        clean.remove("pages");clean.remove("spaces");clean.remove("recentPages");
        String payload=json.writeValueAsString(clean);
        if(payload.length()>2_000_000)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"저장 한도를 초과했습니다.");
        pages.writeMetadata(owner,((Number)workspace.get("revision")).longValue(),payload);
        reminders.reconcile(owner,clean);
    }

    private Map<String,Object> normalizeSpace(Map<String,Object> input,int defaultPosition) {
        String id=input.containsKey("id")?PageContent.id(input.get("id")):UUID.randomUUID().toString();
        String name=string(input.getOrDefault("name","내 스페이스"),200);
        String color=Objects.toString(input.getOrDefault("color","purple"));
        if(!Set.of("purple","blue","green","orange").contains(color))PageContent.bad();
        var space=new LinkedHashMap<String,Object>();
        space.put("id",id);space.put("name",name.isBlank()?"이름 없는 스페이스":name.strip());
        space.put("color",color);space.put("position",position(input.get("position"),defaultPosition));
        space.put("revision",1L);space.put("group",null);
        return space;
    }

    private Map<String,Object> normalizePage(Map<String,Object> input) {
        if(input.containsKey("schemaVersion") && !Integer.valueOf(1).equals(input.get("schemaVersion")))PageContent.bad();
        var page=new LinkedHashMap<String,Object>();
        page.put("id",input.containsKey("id")?PageContent.id(input.get("id")):UUID.randomUUID().toString());
        page.put("space",PageContent.id(input.get("space")));
        Object parent=input.get("parent");
        page.put("parent",parent==null||"".equals(parent)?null:PageContent.id(parent));
        String title=string(input.getOrDefault("title","제목 없는 페이지"),200);
        page.put("title",title.isBlank()?"제목 없는 페이지":title);
        page.put("body",string(input.getOrDefault("body",""),1_000_000));
        Object content=input.get("content");
        PageContent.validate(content);
        if(json.writeValueAsString(content).length()>1_500_000)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        page.put("content",content);
        page.put("schemaVersion",1);
        page.put("favorite",Boolean.TRUE.equals(input.get("favorite")));
        var tags=new LinkedHashSet<String>();
        if(input.get("tags") instanceof List<?> values)for(Object value:values) {
            String tag=string(value,80).strip().toLowerCase(Locale.ROOT);
            if(!tag.isBlank())tags.add(tag);
        } else if(input.get("tags")!=null)PageContent.bad();
        if(tags.size()>30)PageContent.bad();
        page.put("tags",new ArrayList<>(tags));
        var references=new LinkedHashSet<String>();
        if(input.get("vaultRefs") instanceof List<?> values) {
            if(values.size()>50)PageContent.bad();
            for(Object value:values) {
                if(!(value instanceof String ref)||!ref.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))PageContent.bad();
                references.add((String)value);
            }
        } else if(input.get("vaultRefs")!=null)PageContent.bad();
        page.put("vaultRefs",new ArrayList<>(references));
        page.put("position",position(input.get("position"),0));
        page.put("updated",time(input.get("updated")));
        page.put("group",input.get("group"));
        page.put("history",List.of());
        return page;
    }

    private String string(Object value,int max) {
        if(!(value instanceof String text)||text.length()>max)PageContent.bad();
        return (String)value;
    }
    private int position(Object value,int fallback) {
        if(value==null)return fallback;
        if(!(value instanceof Number n)||n.intValue()<0||n.doubleValue()!=n.intValue())PageContent.bad();
        return ((Number)value).intValue();
    }
    private String time(Object value) {
        try {
            if(value instanceof Number n)return Instant.ofEpochMilli(n.longValue()).toString();
            if(value instanceof String s) {
                if(s.length()==10)return LocalDate.parse(s).atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant().toString();
                return Instant.parse(s).toString();
            }
        } catch(RuntimeException ignored) { }
        return Instant.now().toString();
    }

    private Map<String,Object> database(String owner,Map<String,Object> page,long expected) {
        var db=new LinkedHashMap<>(page);
        var stored=new LinkedHashMap<>(page);stored.remove("history");
        db.put("owner",owner);db.put("expected",expected);
        db.put("json",json.writeValueAsString(stored));
        db.put("updated",Timestamp.from(Instant.parse(page.get("updated").toString())));
        return db;
    }
    private Map<String,Object> view(Map<String,Object> row) {
        var value=parse(row.get("json"));value.put("revision",((Number)row.get("revision")).longValue());
        value.put("group",row.get("group"));value.put("history",List.of());return value;
    }
    private Map<String,Object> spaceView(Map<String,Object> row) {
        var value=new LinkedHashMap<>(row);value.remove("group");value.remove("owner");value.remove("expected");return value;
    }
    private void insertSpace(String owner,Map<String,Object> space) {
        var db=new LinkedHashMap<>(space);db.put("owner",owner);pages.insertSpace(db);
    }
    private void insertPage(String owner,Map<String,Object> page,boolean history) {
        pages.insertPage(database(owner,page,0));tags(owner,page);
        if(history)pages.history(database(owner,page,0));
    }
    private void tags(String owner,Map<String,Object> page) {
        String id=page.get("id").toString();pages.deleteTags(owner,id);
        for(Object tag:(List<?>)page.get("tags"))pages.insertTag(owner,id,tag.toString());
    }
    private Map<String,Object> writePage(String owner,Map<String,Object> page,long expected) {
        var value=normalizePage(page);
        validateLinks(owner,value.get("content"));
        value.put("revision",expected+1);value.put("group",page.get("group"));value.put("updated",Instant.now().toString());
        var db=database(owner,value,expected);
        if(pages.updatePage(db)!=1)conflict("페이지가 변경되었습니다. 내 변경 내용을 보관한 뒤 다시 불러오세요.");
        pages.history(db);tags(owner,value);
        var workspace=pages.lockWorkspace(owner);var meta=parse(workspace.get("payload"));
        if(TaskLinks.synchronize(meta,value.get("id").toString(),value.get("content"))) {
            long from=((Number)workspace.get("revision")).longValue();writeMeta(owner,meta);
            value.put("taskState",Map.of("fromRevision",from,"revision",from+1,"tasks",TaskLinks.tasks(meta)));
        }
        return value;
    }
    private Map<String,Object> activePage(String owner,String id) {
        var row=pages.page(owner,PageContent.id(id));
        if(row==null||row.get("group")!=null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"페이지를 찾을 수 없습니다.");
        return view(row);
    }
    private Map<String,Object> activeSpace(String owner,String id) {
        var row=pages.space(owner,PageContent.id(id));
        if(row==null||row.get("group")!=null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"스페이스를 찾을 수 없습니다.");
        return row;
    }
    private void expected(Map<String,Object> value,Object expected) {
        if(((Number)value.get("revision")).longValue()!=PageContent.revision(expected))conflict("다른 변경이 감지되었습니다. 작성 내용을 보관한 뒤 다시 불러오세요.");
    }

    public List<Map<String,Object>> spaces(String owner) {
        ensure(owner);return pages.spaces(owner).stream().filter(p->p.get("group")==null).map(this::spaceView).toList();
    }
    public Map<String,Object> createSpace(String owner,Map<String,Object> body) {
        ensure(owner);var space=normalizeSpace(body,pages.spaces(owner).size());
        if(pages.space(owner,space.get("id").toString())!=null)conflict("이미 존재하는 스페이스 ID입니다.");
        insertSpace(owner,space);return spaceView(space);
    }
    public Map<String,Object> updateSpace(String owner,String id,Map<String,Object> body) {
        ensure(owner);var current=activeSpace(owner,id);expected(current,body.get("revision"));
        var input=new LinkedHashMap<>(current);
        for(String key:List.of("name","color","position"))if(body.containsKey(key))input.put(key,body.get(key));
        var space=normalizeSpace(input,0);long revision=((Number)current.get("revision")).longValue();
        var siblings=pages.spaces(owner).stream().filter(s->s.get("group")==null&&!s.get("id").equals(id)).toList();
        int destination=Math.min(((Number)space.get("position")).intValue(),siblings.size());
        space.put("position",destination);
        space.put("revision",revision+1);space.put("expected",revision);space.put("owner",owner);
        if(pages.updateSpace(space)!=1)conflict("스페이스가 변경되었습니다.");
        if(body.containsKey("position"))for(int i=0;i<siblings.size();i++) {
            var sibling=siblings.get(i);int desired=i>=destination?i+1:i;
            if(((Number)sibling.get("position")).intValue()!=desired) {
                long oldRevision=((Number)sibling.get("revision")).longValue();
                sibling.put("owner",owner);sibling.put("expected",oldRevision);sibling.put("revision",oldRevision+1);sibling.put("position",desired);pages.updateSpace(sibling);
            }
        }
        return spaceView(space);
    }

    public List<Map<String,Object>> allPages(String owner) {
        ensure(owner);return pages.pages(owner).stream().filter(p->p.get("group")==null).map(this::view).toList();
    }
    public Map<String,Object> inspect(String owner,String id) { ensure(owner);return activePage(owner,id); }
    public Map<String,Object> read(String owner,String id) {
        ensure(owner);var page=activePage(owner,id);
        pages.deleteVisit(owner,id);pages.insertVisit(owner,id);return page;
    }
    public Map<String,Object> create(String owner,Map<String,Object> body) {
        ensure(owner);var page=normalizePage(body);activeSpace(owner,page.get("space").toString());
        var existing=pages.page(owner,page.get("id").toString());
        if(!body.containsKey("position"))page.put("position",existing!=null?((Number)existing.get("position")).intValue():allPages(owner).stream().filter(p->Objects.equals(p.get("space"),page.get("space"))&&Objects.equals(p.get("parent"),page.get("parent"))).mapToInt(p->((Number)p.get("position")).intValue()).max().orElse(-1)+1);
        if(existing!=null) {
            var saved=view(existing);boolean identical=existing.get("group")==null && ((Number)saved.get("revision")).longValue()==1;
            for(String field:List.of("space","parent","title","body","content","favorite","tags","vaultRefs","position"))identical &= Objects.equals(saved.get(field),page.get(field));
            if(identical)return saved;
            conflict("이미 존재하는 페이지 ID입니다.");
        }
        if(page.get("parent")!=null) {
            var parent=activePage(owner,page.get("parent").toString());
            if(!Objects.equals(parent.get("space"),page.get("space")))PageContent.bad();
        }
        validateLinks(owner,page.get("content"));
        page.put("revision",1L);page.put("updated",Instant.now().toString());
        insertPage(owner,page,true);pages.insertVisit(owner,page.get("id").toString());return page;
    }
    public Map<String,Object> patch(String owner,String id,Map<String,Object> body) {
        ensure(owner);var page=activePage(owner,id);expected(page,body.get("revision"));
        for(String key:body.keySet())if(!Set.of("revision","title","body","content","favorite","tags","vaultRefs","schemaVersion").contains(key))PageContent.bad();
        for(String key:List.of("title","body","content","favorite","tags","vaultRefs"))if(body.containsKey(key))page.put(key,body.get(key));
        return writePage(owner,page,((Number)page.get("revision")).longValue());
    }

    private List<Map<String,Object>> subtree(String owner,String id) {
        var all=pages.pages(owner).stream().filter(p->p.get("group")==null).map(this::view).toList();
        var children=new HashMap<String,List<Map<String,Object>>>();
        for(var p:all)children.computeIfAbsent(Objects.toString(p.get("parent"),""),key->new ArrayList<>()).add(p);
        var queue=new ArrayDeque<Map<String,Object>>();queue.add(activePage(owner,id));
        var result=new ArrayList<Map<String,Object>>();
        while(!queue.isEmpty()) {var p=queue.remove();result.add(p);queue.addAll(children.getOrDefault(p.get("id").toString(),List.of()));}
        return result;
    }

    public Map<String,Object> move(String owner,String id,Map<String,Object> body) {
        ensure(owner);var current=activePage(owner,id);expected(current,body.get("revision"));
        String space=PageContent.id(body.getOrDefault("space",current.get("space")));activeSpace(owner,space);
        String parent=body.get("parent")==null||"".equals(body.get("parent"))?null:PageContent.id(body.get("parent"));
        var moving=subtree(owner,id);var ids=new HashSet<String>();
        for(var p:moving)ids.add(p.get("id").toString());
        if(parent!=null) {
            var destination=activePage(owner,parent);
            if(ids.contains(parent)||!Objects.equals(destination.get("space"),space))PageContent.bad();
        }
        var siblings=allPages(owner).stream().filter(p->!ids.contains(p.get("id")) && Objects.equals(p.get("space"),space) && Objects.equals(p.get("parent"),parent)).toList();
        int destination=Math.min(position(body.get("position"),0),siblings.size());
        for(int i=0;i<siblings.size();i++) {
            var sibling=siblings.get(i);int desired=i>=destination?i+1:i;
            if(((Number)sibling.get("position")).intValue()!=desired) {sibling.put("position",desired);writePage(owner,sibling,((Number)sibling.get("revision")).longValue());}
        }
        for(var p:moving)pages.detach(owner,p.get("id").toString());
        Map<String,Object> result=null;
        for(var p:moving) {
            long revision=((Number)p.get("revision")).longValue();
            p.put("space",space);
            if(p.get("id").equals(id)) {p.put("parent",parent);p.put("position",destination);}
            var updated=writePage(owner,p,revision);
            if(p.get("id").equals(id))result=updated;
        }
        return result;
    }

    public Map<String,Object> duplicate(String owner,String id,Map<String,Object> body) {
        ensure(owner);var current=activePage(owner,id);expected(current,body.get("revision"));
        var ids=new HashMap<String,String>();var originals=subtree(owner,id);
        for(var p:originals)ids.put(p.get("id").toString(),UUID.randomUUID().toString());
        Map<String,Object> result=null;
        for(var p:originals) {
            String old=p.get("id").toString();p.put("id",ids.get(old));
            if(ids.containsKey(p.get("parent")))p.put("parent",ids.get(p.get("parent")));
            if(old.equals(id))p.put("title",p.get("title").toString().substring(0,Math.min(194,p.get("title").toString().length()))+" (복사)");
            p.put("revision",1L);p.put("updated",Instant.now().toString());
            insertPage(owner,p,true);if(old.equals(id))result=p;
        }
        return result;
    }

    public Map<String,Object> deletePage(String owner,String id,Map<String,Object> body) {
        var workspace=ensure(owner);var p=activePage(owner,id);expected(p,body.get("revision"));
        return trash(owner,parse(workspace.get("payload")),subtree(owner,id),null);
    }
    public Map<String,Object> deleteSpace(String owner,String id,Map<String,Object> body) {
        var workspace=ensure(owner);var space=activeSpace(owner,id);expected(space,body.get("revision"));
        var affected=pages.pages(owner).stream().filter(p->p.get("group")==null&&p.get("space").equals(id)).map(this::view).toList();
        return trash(owner,parse(workspace.get("payload")),affected,space);
    }
    private Map<String,Object> trash(String owner,Map<String,Object> meta,List<Map<String,Object>> affected,Map<String,Object> space) {
        String group=UUID.randomUUID().toString();var ids=new HashSet<String>();
        for(var p:affected) {
            ids.add(p.get("id").toString());pages.deleteShares(owner,p.get("id").toString());p.put("group",group);
            writePage(owner,p,((Number)p.get("revision")).longValue());
        }
        var record=new LinkedHashMap<String,Object>();
        record.put("id",group);record.put("kind",space==null?"pages":"space");
        record.put("title",space==null?affected.getFirst().get("title"):space.get("name"));
        if(space!=null) {
            long revision=((Number)space.get("revision")).longValue();space.put("group",group);
            space.put("revision",revision+1);space.put("expected",revision);space.put("owner",owner);
            pages.updateSpace(space);record.put("spaceId",space.get("id"));
        }
        for(String collection:List.of("tasks","events")) {
            var values=list(meta.get(collection));
            if("tasks".equals(collection))for(var task:values)if(ids.contains(task.get("page")))TaskLinks.cancelNotifications(meta,task.get("id").toString());
            record.put(collection,values.stream().filter(v->ids.contains(v.get("page"))).toList());
            meta.put(collection,values.stream().filter(v->!ids.contains(v.get("page"))).toList());
        }
        var groups=list(meta.get("trash"));groups.add(record);meta.put("trash",groups);writeMeta(owner,meta);
        return record;
    }

    public Map<String,Object> restoreTrash(String owner,String id) {
        var workspace=ensure(owner);var meta=parse(workspace.get("payload"));var groups=list(meta.get("trash"));
        var group=groups.stream().filter(g->Objects.equals(g.get("id"),id)).findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if("space".equals(group.get("kind"))) {
            var space=pages.space(owner,group.get("spaceId").toString());
            long revision=((Number)space.get("revision")).longValue();space.put("expected",revision);
            space.put("revision",revision+1);space.put("group",null);space.put("owner",owner);pages.updateSpace(space);
        }
        var restoring=pages.pages(owner).stream().filter(p->Objects.equals(p.get("group"),id)).map(this::view).toList();
        var ids=new HashSet<String>();for(var p:restoring)ids.add(p.get("id").toString());
        for(var p:restoring) {
            var requiredSpace=pages.space(owner,p.get("space").toString());
            if(requiredSpace==null||requiredSpace.get("group")!=null)conflict("삭제된 스페이스를 먼저 복원하세요.");
            if(p.get("parent")!=null&&!ids.contains(p.get("parent"))) {
                var parent=pages.page(owner,p.get("parent").toString());
                if(parent==null||parent.get("group")!=null)p.put("parent",null);
            }
            p.put("group",null);writePage(owner,p,((Number)p.get("revision")).longValue());
        }
        for(String collection:List.of("tasks","events")) {
            var values=list(meta.get(collection));var existingIds=new HashSet<Object>();for(var v:values)existingIds.add(v.get("id"));
            for(var v:list(group.get(collection)))if(existingIds.add(v.get("id"))) {
                if(v.get("revision") instanceof Number n)v.put("revision",n.longValue()+1);
                values.add(v);
            }
            meta.put(collection,values);
        }
        groups.remove(group);meta.put("trash",groups);writeMeta(owner,meta);
        return Map.of("restored",restoring.size());
    }

    public List<Map<String,Object>> revisions(String owner,String id) {
        ensure(owner);activePage(owner,id);
        return pages.revisions(owner,id).stream().map(r->Map.<String,Object>of("revision",r.get("revision"),"time",r.get("time").toString())).toList();
    }
    public Map<String,Object> revision(String owner,String id,long version) {
        ensure(owner);activePage(owner,id);
        var row=pages.revision(owner,id,version);
        if(row==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return Map.of("page",parse(row.get("json")),"time",row.get("time").toString());
    }
    public Map<String,Object> restoreRevision(String owner,String id,Map<String,Object> body) {
        ensure(owner);var page=activePage(owner,id);expected(page,body.get("revision"));
        long version=PageContent.revision(body.get("version"));
        var old=revision(owner,id,version);
        @SuppressWarnings("unchecked") var snapshot=(Map<String,Object>)old.get("page");
        for(String field:List.of("title","body","content","tags","vaultRefs"))page.put(field,snapshot.get(field));
        return writePage(owner,page,((Number)page.get("revision")).longValue());
    }

    /** Atomic import entry: caller owns the workspace lock and preview/commit transaction. */
    public Map<String,Integer> importGraph(String owner,List<Map<String,Object>> spaces,List<Map<String,Object>> incoming,String mode) {
        ensure(owner);int created=0,replaced=0,skipped=0;
        for(var input:spaces) {
            var clean=normalizeSpace(input,0);String id=clean.get("id").toString();var old=pages.space(owner,id);
            if(old!=null&&old.get("group")!=null)conflict("휴지통 스페이스 ID입니다. 사본 추가를 선택하세요.");
            if(old!=null&&"skip".equals(mode)){skipped++;continue;}
            if(old==null){insertSpace(owner,clean);created++;}
            else {if("copy".equals(mode))conflict("사본 ID가 이미 있습니다. 다시 미리보기 하세요.");long rev=((Number)old.get("revision")).longValue();clean.put("owner",owner);clean.put("expected",rev);clean.put("revision",rev+1);if(pages.updateSpace(clean)!=1)conflict("스페이스가 변경되었습니다.");replaced++;}
        }
        var graph=new LinkedHashMap<String,Map<String,Object>>();
        for(var row:pages.pages(owner))if(row.get("group")==null)graph.put(row.get("id").toString(),view(row));
        var changes=new LinkedHashMap<String,Map<String,Object>>();var originals=new HashMap<String,Map<String,Object>>();
        for(var input:incoming) {
            var clean=normalizePage(input);clean.put("group",null);String id=clean.get("id").toString();var old=pages.page(owner,id);
            if(old!=null&&old.get("group")!=null)conflict("휴지통 페이지 ID입니다. 사본 추가를 선택하세요.");
            if(old!=null&&"skip".equals(mode)){skipped++;continue;}
            if(old!=null&&"copy".equals(mode))conflict("사본 ID가 이미 있습니다. 다시 미리보기 하세요.");
            activeSpace(owner,clean.get("space").toString());
            if(old!=null)originals.put(id,view(old));
            graph.put(id,clean);changes.put(id,clean);
        }
        // Validate the complete resulting tree, including children outside the file.
        for(var page:graph.values()) {
            var seen=new HashSet<String>();var cursor=page;
            while(cursor!=null) {
                if(!seen.add(cursor.get("id").toString()))PageContent.bad();
                Object parent=cursor.get("parent");if(parent==null||"".equals(parent))break;
                cursor=graph.get(parent.toString());
                if(cursor==null||!Objects.equals(page.get("space"),cursor.get("space")))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"복원 후 트리/스페이스가 맞지 않습니다. 하위 페이지를 포함하거나 사본으로 추가하세요.");
            }
        }
        // Detach affected old parents before applying hierarchy reversals. All changes roll back together.
        for(String id:originals.keySet())pages.detach(owner,id);
        // Move all affected space keys with null parents before reattaching their final graph.
        for(var entry:originals.entrySet())if(!Objects.equals(entry.getValue().get("space"),changes.get(entry.getKey()).get("space"))) {
            var temporary=new LinkedHashMap<>(entry.getValue());temporary.put("parent",null);temporary.put("space",changes.get(entry.getKey()).get("space"));
            long rev=((Number)temporary.get("revision")).longValue();
            if(pages.updatePage(database(owner,temporary,rev))!=1)conflict("페이지가 변경되었습니다.");
        }
        var pending=new LinkedHashMap<>(changes);var inserted=new HashSet<String>();
        while(!pending.isEmpty()) {
            boolean progress=false;
            for(var entry:new ArrayList<>(pending.entrySet())) {
                var page=entry.getValue();Object parent=page.get("parent");
                if(parent!=null&&changes.containsKey(parent.toString())&&!originals.containsKey(parent.toString())&&!inserted.contains(parent.toString()))continue;
                String id=entry.getKey();
                if(!originals.containsKey(id)){page.put("revision",1L);page.put("updated",Instant.now().toString());insertPage(owner,page,true);created++;}
                inserted.add(id);pending.remove(id);progress=true;
            }
            if(!progress)PageContent.bad();
        }
        for(var entry:changes.entrySet())if(originals.containsKey(entry.getKey())) {
            writePage(owner,entry.getValue(),((Number)originals.get(entry.getKey()).get("revision")).longValue());replaced++;
        }
        for(var page:changes.values())validateLinks(owner,page.get("content"));
        return Map.of("created",created,"replaced",replaced,"skipped",skipped);
    }

    public Map<String,Object> search(String owner,String query,String space,String type,String tag,String modifiedAfter,int offset) {
        var workspace=ensure(owner);
        if(query==null||query.isBlank())return Map.of("items",List.of(),"total",0);
        if(query.length()>200||offset<0||!Set.of("all","pages","tasks","events").contains(type))PageContent.bad();
        Timestamp after=null;
        try {if(modifiedAfter!=null&&!modifiedAfter.isBlank())after=Timestamp.from(LocalDate.parse(modifiedAfter).atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant());}
        catch(RuntimeException exception){PageContent.bad();}
        String pattern="%"+query.toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        var result=new ArrayList<Map<String,Object>>();
        if("all".equals(type)||"pages".equals(type))for(var row:pages.search(owner,pattern,space,tag==null?"":tag.toLowerCase(Locale.ROOT),after)) {
            var p=view(row);result.add(Map.of("id",p.get("id"),"page",p.get("id"),"title",p.get("title"),"type","pages","space",p.get("space")));
        }
        var byId=new HashMap<String,Map<String,Object>>();for(var p:allPages(owner))byId.put(p.get("id").toString(),p);
        var meta=parse(workspace.get("payload"));
        for(String collection:List.of("tasks","events"))if(type.equals("all")||type.equals(collection))
            for(var item:list(meta.get(collection))) {
                var parent=byId.get(item.get("page"));
                if(parent==null||!Objects.toString(item.get("title"),"").toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
                if(space!=null&&!space.isBlank()&&!space.equals(parent.get("space")))continue;
                if(tag!=null&&!tag.isBlank()&&!((List<?>)parent.get("tags")).contains(tag.toLowerCase(Locale.ROOT)))continue;
                if(after!=null&&Instant.parse(parent.get("updated").toString()).isBefore(after.toInstant()))continue;
                result.add(Map.of("id",item.get("id"),"page",item.get("page"),"title",item.get("title"),"type",collection,"space",parent.get("space")));
            }
        return Map.of("items",result.subList(Math.min(offset,result.size()),Math.min(offset+50,result.size())),"total",result.size(),"offset",offset,"limit",50);
    }
    private void validateLinks(String owner,Object content) {
        if(content==null)return;
        var queue=new ArrayDeque<Object>();queue.add(content);
        while(!queue.isEmpty()) {
            Object value=queue.remove();
            if(value instanceof Map<?,?> map) {
                if(map.get("attrs") instanceof Map<?,?> attrs) {
                    Object target="pageLink".equals(map.get("type"))?attrs.get("pageId"):null;
                    if("link".equals(map.get("type")) && attrs.get("href") instanceof String href && href.startsWith("/?page="))target=href.substring(7);
                    if(target!=null && pages.page(owner,PageContent.id(target))==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"연결할 페이지를 찾을 수 없습니다.");
                }
                if(map.get("content") instanceof List<?> children)queue.addAll(children);
                if(map.get("marks") instanceof List<?> marks)queue.addAll(marks);
            }
        }
    }
    private void conflict(String message) {throw new ResponseStatusException(HttpStatus.CONFLICT,message);}
}
