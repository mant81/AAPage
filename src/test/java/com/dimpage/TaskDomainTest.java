package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:task-domain;MODE=MariaDB;DB_CLOSE_DELAY=-1")
class TaskDomainTest {
    @Autowired TaskService tasks;@Autowired PageService pages;@Autowired WorkspaceMapper users;
    final ObjectMapper json=new ObjectMapper();
    String account(){String id=UUID.randomUUID().toString();users.insertUser(Map.of("id",id,"email",id+"@example.test","name","업무 검증","passwordHash","unused-fixture"));users.createWorkspace(id,"{\"spaces\":[{\"id\":\"s\",\"name\":\"스페이스\"}],\"pages\":[],\"tasks\":[],\"trash\":[],\"notifications\":[]}");return id;}
    long rev(Map<String,Object> value){return ((Number)value.get("revision")).longValue();}
    String id(Map<String,Object> value){return value.get("id").toString();}
    Object content(String title,boolean checked){return Map.of("type","doc","content",List.of(Map.of("type","taskList","content",List.of(Map.of("type","taskItem","attrs",Map.of("checked",checked,"itemId","item-one"),"content",List.of(Map.of("type","paragraph","content",List.of(Map.of("type","text","text",title)))))))));}
    Map<String,Object> source(String owner){return pages.create(owner,Map.of("space","s","title","원본","content",content("한글 체크 항목",false),"body","- [ ] 한글 체크 항목"));}
    void status(int code,Runnable call){assertEquals(code,assertThrows(ResponseStatusException.class,call::run).getStatusCode().value());}
    @SuppressWarnings("unchecked") Map<String,Object> meta(String owner){return (Map<String,Object>)pages.snapshot(owner).get("data");}
    @Test void legacyTasksUpgradeWithoutInventingCompletionTimeAndCannotBeOverwritten(){
        String owner=account();var p=source(owner);pages.saveMetadata(owner,0,Map.of("tasks",List.of(Map.of("id","legacy","title","이전 업무","page",id(p),"status","완료"))));
        var task=tasks.list(owner).getFirst();assertEquals("legacy",id(task));assertEquals(1,rev(task));assertNull(task.get("completedAt"));long revision=((Number)users.load(owner).get("revision")).longValue();
        tasks.list(owner);assertEquals(revision,((Number)users.load(owner).get("revision")).longValue());
        status(409,()->pages.saveMetadata(owner,revision,Map.of("tasks",List.of())));
        status(409,()->pages.saveMetadata(owner,revision,Map.of("taskProtocol",1)));
        String invalid=account();var source=source(invalid);var duplicate=Map.of("id","same","page",id(source),"title","원본");
        pages.saveMetadata(invalid,0,Map.of("tasks",List.of(duplicate,duplicate)));
        String original=users.load(invalid).get("payload").toString();status(409,()->tasks.list(invalid));assertEquals(original,users.load(invalid).get("payload"));
    }
    @Test void concurrentRegistrationIsIdempotentAndIsolated() throws Exception {
        String owner=account(),other=account();var p=source(owner);var body=Map.<String,Object>of("page",id(p),"sourceItem","item-one");
        try(var pool=Executors.newFixedThreadPool(2)){var a=pool.submit(()->tasks.create(owner,body));var b=pool.submit(()->tasks.create(owner,body));assertEquals(id(a.get()),id(b.get()));}
        assertEquals(1,tasks.list(owner).size());var task=tasks.list(owner).getFirst();
        status(404,()->tasks.read(other,id(task)));status(404,()->tasks.create(other,body));status(404,()->tasks.patch(other,id(task),Map.of("revision",1,"status","완료")));
    }
    @Test void pageEditsSynchronizeTitleCompletionAndDetachMissingSource(){
        String owner=account();var p=source(owner);var task=tasks.create(owner,Map.of("page",id(p),"sourceItem","item-one"));
        var updated=pages.patch(owner,id(p),Map.of("revision",1,"content",content("변경한 제목",true),"body","- [x] 변경한 제목"));
        var current=tasks.read(owner,id(task));assertEquals("변경한 제목",current.get("title"));assertEquals("완료",current.get("status"));assertNotNull(current.get("completedAt"));assertEquals(2,rev(current));assertTrue(updated.containsKey("taskState"));
        pages.patch(owner,id(p),Map.of("revision",2,"content",Map.of("type","doc","content",List.of(Map.of("type","paragraph"))),"body",""));
        assertNull(tasks.read(owner,id(task)).get("sourceItem"));assertEquals("변경한 제목",tasks.read(owner,id(task)).get("title"));
    }
    @Test void taskCompletionUpdatesOriginalDocumentAndRevisionConflictPreservesState(){
        String owner=account();var p=source(owner);var task=tasks.create(owner,Map.of("page",id(p),"sourceItem","item-one"));
        var completed=tasks.patch(owner,id(task),Map.of("revision",1,"status","완료","description","설명","checklist",List.of(Map.of("id","sub","text","세부 항목","checked",true))));
        assertNotNull(completed.get("completedAt"));assertEquals(2,rev(completed));assertTrue(TaskLinks.checked(TaskLinks.items(pages.read(owner,id(p)).get("content")).get("item-one")));
        assertTrue(pages.read(owner,id(p)).get("body").toString().startsWith("- [x]"));assertEquals(2,pages.revisions(owner,id(p)).size());
        status(409,()->tasks.patch(owner,id(task),Map.of("revision",1,"status","예정")));
        status(400,()->tasks.patch(owner,id(task),Map.of("revision",2,"title","임의 변경")));
        var resumed=tasks.patch(owner,id(task),Map.of("revision",2,"status","진행 중"));assertNull(resumed.get("completedAt"));assertFalse(TaskLinks.checked(TaskLinks.items(pages.read(owner,id(p)).get("content")).get("item-one")));
        pages.restoreRevision(owner,id(p),Map.of("revision",3,"version",2));assertEquals("완료",tasks.read(owner,id(task)).get("status"));assertEquals(4,rev(tasks.read(owner,id(task))));
        var taskList=((Map<?,?>)content("실제 항목",false)).get("content");
        var rich=Map.of("type","doc","content",List.of(Map.of("type","codeBlock","content",List.of(Map.of("type","text","text","```\n- [ ] 예시"))),((List<?>)taskList).getFirst()));
        var fenced=pages.create(owner,Map.of("space","s","content",rich,"body","````\n```\n- [ ] 예시\n````\n\n- [ ] 실제 항목"));
        var linked=tasks.create(owner,Map.of("page",id(fenced),"sourceItem","item-one"));tasks.patch(owner,id(linked),Map.of("revision",1,"status","완료"));
        String markdown=pages.read(owner,id(fenced)).get("body").toString();assertTrue(markdown.contains("- [ ] 예시"));assertTrue(markdown.endsWith("- [x] 실제 항목"));
    }
    @Test void deletePreservesSourceAndCancelsOnlyUnreadTaskReminder(){
        String owner=account();var p=source(owner);pages.saveMetadata(owner,0,Map.of("notifications",List.of(Map.of("id","unread","task","task-fixed","kind","task-reminder","read",false),Map.of("id","read","task","task-fixed","kind","task-reminder","read",true),Map.of("id","activity","task","task-fixed","kind","activity","read",false))));
        var task=tasks.create(owner,Map.of("id","task-fixed","page",id(p),"sourceItem","item-one"));tasks.delete(owner,id(task),1);
        assertEquals(0,tasks.list(owner).size());assertTrue(TaskLinks.items(pages.read(owner,id(p)).get("content")).containsKey("item-one"));assertEquals(2,((List<?>)meta(owner).get("notifications")).size());
        status(404,()->tasks.delete(owner,id(task),1));
    }
    @Test void trashRestoreInvalidatesStaleTaskRevisionAndDuplicateDoesNotCopyTasks(){
        String owner=account();var p=source(owner);var task=tasks.create(owner,Map.of("page",id(p),"sourceItem","item-one"));pages.duplicate(owner,id(p),Map.of("revision",1));assertEquals(1,tasks.list(owner).size());
        var group=pages.deletePage(owner,id(p),Map.of("revision",1));status(404,()->tasks.read(owner,id(task)));pages.restoreTrash(owner,id(group));assertEquals(2,rev(tasks.read(owner,id(task))));status(409,()->tasks.patch(owner,id(task),Map.of("revision",1,"status","완료")));
    }
    @Test void independentTaskSavesAndManualCreateRetryPreserveOtherFields(){
        String owner=account();var p=source(owner);var body=Map.<String,Object>of("id","manual","page",id(p),"title","직접 업무","due","2026-12-01","priority","높음");var a=tasks.create(owner,body);assertEquals(id(a),id(tasks.create(owner,body)));var b=tasks.create(owner,Map.of("page",id(p),"title","다른 업무"));
        tasks.patch(owner,id(a),Map.of("revision",1,"description","수정"));tasks.patch(owner,id(b),Map.of("revision",1,"status","보류"));assertEquals("수정",tasks.read(owner,id(a)).get("description"));assertEquals("높음",tasks.read(owner,id(a)).get("priority"));
        status(400,()->tasks.patch(owner,id(a),Map.of("revision",2,"due","invalid-date")));
        status(400,()->tasks.create(owner,Map.of("page",id(p),"status","unknown")));
        assertEquals(2,tasks.list(owner).size());
    }
}
