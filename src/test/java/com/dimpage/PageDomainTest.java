package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:page-domain;MODE=MariaDB;DB_CLOSE_DELAY=-1")
class PageDomainTest {
    @Autowired PageService service;
    @Autowired WorkspaceMapper users;
    @Autowired JdbcTemplate jdbc;
    final ObjectMapper json=new ObjectMapper();
    String account(Map<String,Object> legacy) {
        String id=UUID.randomUUID().toString();
        users.insertUser(Map.of("id",id,"email",id+"@example.test","name","페이지 검증","passwordHash","fixture-unused"));
        users.createWorkspace(id,json.writeValueAsString(legacy));return id;
    }
    String account(){return account(Map.of("spaces",List.of(Map.of("id","s","name","개인")),"pages",List.of(),"tasks",List.of(),"events",List.of(),"trash",List.of()));}
    Map<String,Object> page(String owner,String title){return service.create(owner,Map.of("space","s","title",title,"body","한글 본문"));}
    long rev(Map<String,Object> p){return ((Number)p.get("revision")).longValue();}
    String id(Map<String,Object> p){return p.get("id").toString();}
    void status(int code,Runnable action){assertEquals(code,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
    @SuppressWarnings("unchecked") Map<String,Object> data(String owner){return (Map<String,Object>)service.snapshot(owner).get("data");}
    @Test void migratesStableIdsHistoryTrashAndOpaqueVaultExactlyOnce(){
        var legacy=new LinkedHashMap<String,Object>();
        legacy.put("spaces",List.of(Map.of("id","s","name","기존")));
        legacy.put("pages",List.of(Map.of("id","child","space","s","parent","parent","title","하위"),Map.of("id","parent","space","s","title","현재","body","본문","history",List.of(Map.of("title","이전","body","예전 본문","time",1700000000000L)))));
        legacy.put("trash",List.of(Map.of("id","deleted","pages",List.of(Map.of("id","gone","space","s","title","삭제")),"tasks",List.of(Map.of("id","task","page","gone")),"events",List.of())));
        legacy.put("vault",Map.of("opaque","unchanged-import-fixture"));
        String owner=account(legacy);var snapshot=service.snapshot(owner);
        assertEquals(2,snapshot.get("protocolVersion"));assertEquals(0L,((Number)snapshot.get("revision")).longValue());
        assertEquals(2,service.allPages(owner).size());assertEquals(2,service.revisions(owner,"parent").size());
        assertEquals("예전 본문",((Map<?,?>)service.revision(owner,"parent",1).get("page")).get("body"));
        assertEquals(legacy.get("vault"),data(owner).get("vault"));
        service.snapshot(owner);assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM dim_pages WHERE owner_id=?",Integer.class,owner));
        service.restoreTrash(owner,"deleted");assertEquals("삭제",service.read(owner,"gone").get("title"));
        assertEquals(1,((List<?>)data(owner).get("tasks")).size());
    }
    @Test void opaqueVaultReferencesSurviveHistoryDuplicateTrashAndRejectMetadata() {
        String owner=account(), other=account(), ref=UUID.randomUUID().toString();
        var p=service.create(owner,Map.of("space","s","title","비밀 연결","vaultRefs",List.of(ref,ref)));
        assertEquals(List.of(ref),p.get("vaultRefs"));
        status(404,()->service.patch(other,id(p),Map.of("revision",1,"vaultRefs",List.of(ref))));
        status(400,()->service.patch(owner,id(p),Map.of("revision",1,"vaultRefs",List.of(Map.of("id",ref,"name","secret")))));
        status(400,()->service.patch(owner,id(p),Map.of("revision",1,"vaultRefs",List.of("private-name"))));
        status(400,()->service.patch(owner,id(p),Map.of("revision",1,"vaultRefs",Collections.nCopies(51,ref))));
        assertEquals(1,service.revisions(owner,id(p)).size());
        var edited=service.patch(owner,id(p),Map.of("revision",1,"vaultRefs",List.of()));
        status(409,()->service.patch(owner,id(p),Map.of("revision",1,"vaultRefs",List.of(ref))));
        var restored=service.restoreRevision(owner,id(p),Map.of("revision",rev(edited),"version",1));
        assertEquals(List.of(ref),restored.get("vaultRefs"));
        var copy=service.duplicate(owner,id(p),Map.of("revision",rev(restored)));
        assertEquals(List.of(ref),service.read(owner,copy.get("id").toString()).get("vaultRefs"));
        var trashed=service.deletePage(owner,id(p),Map.of("revision",rev(restored)));
        service.restoreTrash(owner,trashed.get("id").toString());
        assertEquals(List.of(ref),service.read(owner,id(p)).get("vaultRefs"));
    }
    @Test void invalidLegacyTreeRollsBackWithoutChangingPayload(){
        var legacy=Map.<String,Object>of("spaces",List.of(Map.of("id","s","name","개인")),"pages",List.of(Map.of("id","a","space","s","parent","b"),Map.of("id","b","space","s","parent","a")));
        String owner=account(legacy);status(409,()->service.snapshot(owner));
        assertEquals(1,users.load(owner).get("protocol"));assertEquals(json.writeValueAsString(legacy),users.load(owner).get("payload"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dim_spaces WHERE owner_id=?",Integer.class,owner));
    }
    @Test void independentPagesSaveAndSamePageConflictsKeepHistoryAtomic() throws Exception {
        String owner=account();var a=page(owner,"A");var b=page(owner,"B");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var one=pool.submit(()->service.patch(owner,id(a),Map.of("revision",1,"body","A 수정")));
            var two=pool.submit(()->service.patch(owner,id(b),Map.of("revision",1,"body","B 수정")));
            assertEquals(2,rev(one.get()));assertEquals(2,rev(two.get()));
            var start=new CountDownLatch(1);
            Callable<Integer> edit=()->{start.await();try{service.patch(owner,id(a),Map.of("revision",2,"body","동시 편집"));return 200;}catch(ResponseStatusException e){return e.getStatusCode().value();}};
            var x=pool.submit(edit);var y=pool.submit(edit);start.countDown();assertEquals(Set.of(200,409),Set.of(x.get(),y.get()));
        }
        assertEquals(3,service.revisions(owner,id(a)).size());assertEquals(2,service.revisions(owner,id(b)).size());
    }
    @Test void ownershipCycleSpaceAndCanonicalOverwriteAreRejected(){
        String owner=account(),other=account();var root=page(owner,"루트");var child=service.create(owner,Map.of("space","s","parent",id(root),"title","하위"));
        status(404,()->service.read(other,id(root)));
        status(404,()->service.patch(other,id(root),Map.of("revision",1,"body","침범")));
        status(404,()->service.create(other,Map.of("space","s","parent",id(root))));
        status(400,()->service.move(owner,id(root),Map.of("revision",1,"parent",id(child))));
        service.createSpace(owner,Map.of("id","another","name","다른 스페이스"));
        status(400,()->service.move(owner,id(child),Map.of("revision",1,"space","another","parent",id(root))));
        status(409,()->service.saveMetadata(owner,0,Map.of("pages",List.of())));
        status(404,()->service.saveMetadata(other,0,Map.of("tasks",List.of(Map.of("id","forged","page",id(root))))));
        assertEquals(id(root),service.read(owner,id(child)).get("parent"));
    }
    @Test void crossSpaceSubtreeMoveDuplicateAndNewVersionRestore(){
        String owner=account();var root=page(owner,"원본");var child=service.create(owner,Map.of("space","s","parent",id(root),"title","하위"));
        service.createSpace(owner,Map.of("id","destination","name","목적지"));
        var moved=service.move(owner,id(root),Map.of("revision",1,"space","destination","position",2));
        assertEquals("destination",service.read(owner,id(child)).get("space"));
        var copy=service.duplicate(owner,id(root),Map.of("revision",rev(moved)));
        assertNotEquals(id(root),id(copy));assertEquals(4,service.allPages(owner).size());
        assertTrue(service.allPages(owner).stream().anyMatch(p->id(copy).equals(p.get("parent"))));
        var edit=service.patch(owner,id(root),Map.of("revision",rev(moved),"title","새 이름","body","변경"));
        var restored=service.restoreRevision(owner,id(root),Map.of("revision",rev(edit),"version",1));
        assertEquals("원본",restored.get("title"));assertEquals("destination",restored.get("space"));assertEquals(4,rev(restored));
    }
    @Test void trashRestoresLinkedObjectsAndSpaceAndKeepsOtherTrashSeparate(){
        String owner=account();var root=page(owner,"상위");var child=service.create(owner,Map.of("space","s","parent",id(root),"title","하위"));
        service.saveMetadata(owner,0,Map.of("tasks",List.of(Map.of("id","t","page",id(child))),"events",List.of(Map.of("id","e","page",id(root)))));
        var childTrash=service.deletePage(owner,id(child),Map.of("revision",1));
        var space=service.spaces(owner).getFirst();var spaceTrash=service.deleteSpace(owner,"s",Map.of("revision",rev(space)));
        status(409,()->service.restoreTrash(owner,id(childTrash)));
        service.restoreTrash(owner,id(spaceTrash));assertEquals(1,service.allPages(owner).size());
        service.restoreTrash(owner,id(childTrash));assertEquals(2,service.allPages(owner).size());
        assertEquals(1,((List<?>)data(owner).get("tasks")).size());assertEquals(1,((List<?>)data(owner).get("events")).size());
        assertEquals(id(root),service.read(owner,id(child)).get("parent"));
    }
    @Test void orphanRestoreBecomesRootAndRepeatedRestoreDoesNotDuplicate(){
        String owner=account();var root=page(owner,"상위");var child=service.create(owner,Map.of("space","s","parent",id(root)));
        var group=service.deletePage(owner,id(child),Map.of("revision",1));service.deletePage(owner,id(root),Map.of("revision",1));
        service.restoreTrash(owner,id(group));assertNull(service.read(owner,id(child)).get("parent"));
        status(404,()->service.restoreTrash(owner,id(group)));assertEquals(1,service.allPages(owner).size());
    }
    @Test void filteredSearchEscapesWildcardsExcludesOtherOwnerTrashAndVault(){
        String owner=account(),other=account();var p=page(owner,"검색 %_ <img onerror=alert(1)>");page(other,"검색 다른 사용자");
        p=service.patch(owner,id(p),Map.of("revision",1,"tags",List.of("Release")));
        String cipher=Base64.getEncoder().encodeToString(new byte[48]);
        var vault=Map.of("version",1,"kdf","PBKDF2-SHA256","iterations",600000,"salt",Base64.getEncoder().encodeToString(new byte[16]),"iv",Base64.getEncoder().encodeToString(new byte[12]),"ciphertext",cipher);
        service.saveMetadata(owner,0,Map.of("vault",vault,"tasks",List.of(Map.of("id","t","page",id(p),"title","검색 업무")),"events",List.of(Map.of("id","e","page",id(p),"title","검색 일정"))));
        assertEquals(0,service.search(owner,cipher,"","all","","",0).get("total"));
        assertEquals(3,service.search(owner,"검색","s","all","release","2020-01-01",0).get("total"));
        assertEquals(1,service.search(owner,"%_","","pages","","",0).get("total"));
        assertEquals(0,service.search(owner,"검색","wrong","all","","",0).get("total"));
        assertEquals(0,service.search(owner,"검색","","pages","missing","",0).get("total"));
        assertEquals(0,service.search(owner,"검색","","all","","2099-01-01",0).get("total"));
        assertEquals(0,service.search(owner,"ciphertext-fixture","","all","","",0).get("total"));
        service.deletePage(owner,id(p),Map.of("revision",rev(p)));assertEquals(0,service.search(owner,"검색","","all","","",0).get("total"));
    }
    @Test void deepUnorderedTreeMigratesWithoutRecursionLimitAndKeepsIds() {
        var chain=new ArrayList<Map<String,Object>>();
        for(int i=79;i>=0;i--) {
            var node=new LinkedHashMap<String,Object>(Map.of("id","deep-"+i,"space","s","title","깊이 "+i));
            if(i>0)node.put("parent","deep-"+(i-1));chain.add(node);
        }
        String owner=account(Map.of("spaces",List.of(Map.of("id","s","name","스페이스")),"pages",chain));
        assertEquals(80,service.allPages(owner).size());
        assertEquals("deep-78",service.read(owner,"deep-79").get("parent"));
        service.createSpace(owner,Map.of("id","target","name","목적지"));
        service.move(owner,"deep-0",Map.of("revision",1,"space","target"));
        assertEquals("target",service.read(owner,"deep-79").get("space"));
        assertEquals(80,service.allPages(owner).size());
    }
    @Test void creationRetryIsIdempotentAndMetadataRevisionCannotClobber() {
        String owner=account();var body=Map.<String,Object>of("id","retry-stable-id","space","s","title","재시도");
        var first=service.create(owner,body);var repeated=service.create(owner,body);
        assertEquals(first,repeated);assertEquals(1,service.allPages(owner).size());assertEquals(1,service.revisions(owner,id(first)).size());
        status(409,()->service.create(owner,Map.of("id",id(first),"space","s","title","다른 내용")));
        service.saveMetadata(owner,0,Map.of("settings",Map.of("value","preserved")));
        status(409,()->service.saveMetadata(owner,0,Map.of("settings",Map.of("value","stale"))));
        assertEquals(Map.of("value","preserved"),data(owner).get("settings"));
        assertEquals(List.of(id(first)),data(owner).get("recentPages"));
        var second=service.createSpace(owner,Map.of("id","second","name","둘째"));
        service.updateSpace(owner,"second",Map.of("revision",rev(second),"position",0));
        assertEquals(List.of("second","s"),service.spaces(owner).stream().map(p->p.get("id")).toList());
        assertEquals(1,service.spaces(owner).get(1).get("position"));
        status(409,()->service.updateSpace(owner,"s",Map.of("revision",1,"name","오래된 이름")));
    }
    @Test void scriptBlocksUnsafeLinksAndOversizedTitlesDoNotWrite(){
        String owner=account();var p=page(owner,"안전");
        for(Object content:List.of(Map.of("type","doc","content",List.of(Map.of("type","script"))),
            Map.of("type","doc","content",List.of(Map.of("type","text","text","링크","marks",List.of(Map.of("type","link","attrs",Map.of("href","javascript:alert(1)"))))))))
            status(400,()->service.patch(owner,id(p),Map.of("revision",1,"content",content)));
        status(400,()->service.patch(owner,id(p),Map.of("revision",1,"title","x".repeat(201))));
        assertEquals(1,service.revisions(owner,id(p)).size());assertEquals(1,rev(service.read(owner,id(p))));
    }
}
