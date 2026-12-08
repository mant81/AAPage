package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:transfers;MODE=MariaDB;DB_CLOSE_DELAY=-1","dimpage.reminders.enabled=false"})
class TransferDomainTest {
    @Autowired TransferService service;@Autowired PageService pages;@Autowired TaskService tasks;@Autowired CalendarService calendar;
    @Autowired WorkspaceMapper users;@Autowired TransferMapper transfers;@Autowired PasswordEncoder encoder;@Autowired JdbcTemplate jdbc;@Autowired TransferCleanup cleanup;
    final String password="Transfer-fixture-password-2026";
    Map<String,Object> user(){String id=UUID.randomUUID().toString(),email=id+"@example.test";users.insertUser(Map.of("id",id,"email",email,"name","복원 검증","passwordHash",encoder.encode(password)));users.createWorkspace(id,"{\"schemaVersion\":1,\"spaces\":[],\"pages\":[],\"tasks\":[],\"events\":[],\"trash\":[]}");calendar.initialize(id);return users.findUser(email);}
    String id(Map<String,Object> user){return user.get("id").toString();}
    int count(String table,String owner){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE owner_id=?",Integer.class,owner);}
    Map<String,Object> fixture(Map<String,Object> user) {
        String owner=id(user);pages.createSpace(owner,Map.of("id","s","name","기존 공간"));
        pages.create(owner,Map.of("id","p","space","s","title","부모","body","원본"));
        var content=TransferFormat.object(TransferFormat.JSON.readValue("""
            {"type":"doc","content":[
              {"type":"paragraph","content":[{"type":"text","text":"부모 링크","marks":[{"type":"link","attrs":{"href":"/?page=p"}}]}]},
              {"type":"taskList","content":[{"type":"taskItem","attrs":{"itemId":"stable-item","checked":false},"content":[{"type":"paragraph","content":[{"type":"text","text":"연결 업무"}]}]}]}
            ]}
            """,Map.class));
        pages.create(owner,Map.of("id","c","space","s","parent","p","title","하위","body","\n[부모](/?page=p)\n`[코드](/?page=p)`\n```md\n[코드](/?page=p)\n```","content",content));
        tasks.create(owner,Map.of("id","t","page","c","sourceItem","stable-item","description","업무 설명","due","2027-01-05","timezone","Asia/Seoul","remindMinutes",15));
        calendar.create(owner,Map.of("id","e","page","c","title","반복 일정","localStart","2027-01-05T09:00","localEnd","2027-01-05T10:00","frequency","WEEKLY","count",3));
        calendar.patch(owner,"e",Map.of("revision",1,"scope","single","occurrence","2027-01-12","title","예외 일정"));
        return exported(user,false,"json");
    }
    Map<String,Object> exported(Map<String,Object> user,boolean vault,String format){var prepared=service.export(user,Map.of("password",password,"format",format,"includeVault",vault,"consent",vault));return TransferFormat.decode(service.download(id(user),prepared.get("id").toString(),prepared.get("token")).bytes());}
    Map<String,Object> preview(Map<String,Object> user,Map<String,Object> manifest,String mode){return service.preview(user,Map.of("password",password,"manifest",manifest,"mode",mode));}
    Map<String,Object> commit(Map<String,Object> user,Map<String,Object> preview){return service.commit(id(user),preview.get("id").toString(),preview.get("token"));}
    void status(int expected,Runnable action){assertEquals(expected,assertThrows(ResponseStatusException.class,action::run).getStatusCode().value());}
    Map<String,Object> data(Map<String,Object> manifest){return TransferFormat.object(manifest.get("data"));}
    List<Map<String,Object>> items(Map<String,Object> manifest,String field){return TransferFormat.list(data(manifest).get(field));}
    @Test void exportRequiresReauthenticationConsentOwnerBoundSingleUseAndNoPrivateSettings() {
        var owner=user();fixture(owner);var other=user();
        status(403,()->service.export(owner,Map.of("password","wrong-password-value","format","json")));
        status(400,()->service.export(owner,Map.of("password",password,"format","json","includeVault",true)));
        var prepared=service.export(owner,Map.of("password",password,"format","bundle"));
        String transfer=prepared.get("id").toString();Object token=prepared.get("token");
        status(404,()->service.download(id(other),transfer,token));status(404,()->service.download(id(owner),transfer,"A".repeat(43)));
        var result=TransferFormat.decode(service.download(id(owner),transfer,token).bytes());
        assertEquals(Set.of("spaces","pages","tasks","events"),data(result).keySet());assertEquals(2,items(result,"pages").size());
        status(410,()->service.download(id(owner),transfer,token));assertNull(transfers.lock(id(owner),transfer).get("payload"));
        assertFalse(service.history(id(owner)).toString().contains(token.toString()));assertTrue(service.history(id(other)).isEmpty());
    }
    @Test void previewRollsBackAndCopyRemapsTreeLinksTasksExceptionsAndCommitIsIdempotent() {
        var source=user();var manifest=fixture(source);var target=user();
        String before=users.load(id(target)).toString();var plan=preview(target,manifest,"copy");assertEquals("READY",plan.get("state"));
        assertEquals(before,users.load(id(target)).toString());assertEquals(0,count("dim_pages",id(target)));assertEquals(0,count("dim_page_revisions",id(target)));
        var receipt=commit(target,plan);assertEquals("APPLIED",receipt.get("state"));assertEquals(receipt,commit(target,plan));
        var restored=exported(target,false,"json");assertEquals(2,items(restored,"pages").size());
        var parent=items(restored,"pages").stream().filter(p->"부모".equals(p.get("title"))).findFirst().orElseThrow();var child=items(restored,"pages").stream().filter(p->"하위".equals(p.get("title"))).findFirst().orElseThrow();
        assertNotEquals("p",parent.get("id"));assertEquals(parent.get("id"),child.get("parent"));
        assertTrue(child.get("body").toString().startsWith("\n[부모](/?page="+parent.get("id")));
        assertTrue(child.get("body").toString().contains("`[코드](/?page=p)`"));assertTrue(child.get("body").toString().contains("```md\n[코드](/?page=p)\n```"));
        assertTrue(TransferFormat.JSON.writeValueAsString(child.get("content")).contains("/?page="+parent.get("id")));
        assertEquals(child.get("id"),items(restored,"tasks").getFirst().get("page"));assertEquals("stable-item",items(restored,"tasks").getFirst().get("sourceItem"));
        var exceptions=TransferFormat.object(items(restored,"events").getFirst().get("exceptions"));assertEquals(child.get("id"),TransferFormat.object(exceptions.get("2027-01-12")).get("page"));
        assertEquals(2,pages.allPages(id(source)).size());
    }
    @Test void skipAndReplacePreserveUnrelatedDataAndHistory() {
        var owner=user();var manifest=fixture(owner);pages.create(id(owner),Map.of("id","unrelated","space","s","title","별도 문서"));
        int histories=count("dim_page_revisions",id(owner));var skip=preview(owner,manifest,"skip");assertEquals("READY",skip.get("state"));commit(owner,skip);assertEquals(histories,count("dim_page_revisions",id(owner)));
        items(manifest,"pages").stream().filter(p->"p".equals(p.get("id"))).findFirst().orElseThrow().put("title","교체 제목");var replace=preview(owner,manifest,"replace");assertEquals("READY",replace.get("state"));commit(owner,replace);
        assertEquals("교체 제목",pages.read(id(owner),"p").get("title"));assertEquals("별도 문서",pages.read(id(owner),"unrelated").get("title"));assertEquals(3,pages.allPages(id(owner)).size());assertTrue(count("dim_page_revisions",id(owner))>histories);
    }
    @Test void stalePreviewFailsWithoutPartialWritesAndRecordsFailure() {
        var source=user();var manifest=fixture(source);var target=user();var plan=preview(target,manifest,"copy");
        pages.createSpace(id(target),Map.of("id","intervening","name","다른 창"));status(409,()->commit(target,plan));
        assertEquals(0,pages.allPages(id(target)).size());assertEquals("FAILED",transfers.lock(id(target),plan.get("id").toString()).get("state"));assertNull(transfers.lock(id(target),plan.get("id").toString()).get("payload"));
        assertEquals("APPLIED",commit(target,preview(target,manifest,"copy")).get("state"));
    }
    @Test void invalidLateEventRollsBackAllPagesTasksAndKeepsFailureReceipt() {
        var source=user();var manifest=fixture(source);var target=user();int spacesBefore=count("dim_spaces",id(target));items(manifest,"events").getFirst().put("timezone","Invalid/Timezone");
        var result=preview(target,manifest,"copy");assertEquals("FAILED",result.get("state"));assertFalse(result.containsKey("token"));assertEquals(0,count("dim_pages",id(target)));assertEquals(spacesBefore,count("dim_spaces",id(target)));assertEquals(0,tasks.list(id(target)).size());assertEquals(0,calendar.calendar(id(target),"2027-01-01","2027-02-01","Asia/Seoul").get("events") instanceof List<?> values?values.size():-1);
    }
    @Test void foreignParentCycleAndTrashCollisionNeverReadOrRestoreOtherData() {
        var source=user();var manifest=fixture(source);var target=user();items(manifest,"pages").getFirst().put("parent","foreign-parent");assertEquals("FAILED",preview(target,manifest,"replace").get("state"));
        manifest=exported(source,false,"json");for(var page:items(manifest,"pages"))page.put("parent","p");assertEquals("FAILED",preview(target,manifest,"replace").get("state"));
        var own=fixture(target);pages.deletePage(id(target),"p",Map.of("revision",1));assertEquals("FAILED",preview(target,own,"replace").get("state"));assertEquals(0,pages.allPages(id(target)).size());
    }
    @Test void replacementReversesHierarchyAndChangesSpaceWithCompositeForeignKeys() {
        var owner=user();var manifest=fixture(owner);
        items(manifest,"spaces").add(new LinkedHashMap<>(Map.of("id","new-space","name","새 공간")));
        for(var page:items(manifest,"pages")){page.put("space","new-space");page.put("parent","p".equals(page.get("id"))?"c":null);}
        var plan=preview(owner,manifest,"replace");assertEquals("READY",plan.get("state"),plan.toString());commit(owner,plan);
        assertEquals("c",pages.read(id(owner),"p").get("parent"));assertNull(pages.read(id(owner),"c").get("parent"));assertEquals("new-space",pages.read(id(owner),"c").get("space"));
    }
    @Test void droppedExternalInternalLinksDoNotBindOtherOwnersAndCodeIsPreserved() {
        var owner=user();var manifest=fixture(owner);var target=user();
        var child=items(manifest,"pages").stream().filter(p->"c".equals(p.get("id"))).findFirst().orElseThrow();
        var doc=TransferFormat.object(child.get("content"));var paragraph=TransferFormat.object(((List<?>)doc.get("content")).getFirst());var text=TransferFormat.object(((List<?>)paragraph.get("content")).getFirst());
        TransferFormat.object(((List<?>)text.get("marks")).getFirst()).put("attrs",Map.of("href","/?page=foreign"));
        var plan=preview(target,manifest,"copy");assertEquals("READY",plan.get("state"));assertEquals(1,plan.get("removedLinks"));commit(target,plan);
        var restored=pages.allPages(id(target)).stream().filter(p->"하위".equals(p.get("title"))).findFirst().orElseThrow();assertFalse(TransferFormat.JSON.writeValueAsString(restored.get("content")).contains("foreign"));
    }
    @Test void expiredAndWrongOwnerTokensDoNotApplyAndCleanupDropsPayload() {
        var source=user();var manifest=fixture(source);var target=user();var other=user();var plan=preview(target,manifest,"copy");
        status(404,()->service.commit(id(other),plan.get("id").toString(),plan.get("token")));
        jdbc.update("UPDATE dim_data_transfers SET expires_ms=0 WHERE owner_id=?",id(target));status(410,()->commit(target,plan));cleanup.expire();assertEquals(0,count("dim_data_transfers",id(target)));assertEquals(0,pages.allPages(id(target)).size());
    }
    @Test void duplicateIdsUnknownVersionsAndMaliciousZipAreRejected() throws Exception {
        var source=user();var manifest=fixture(source);items(manifest,"pages").add(new LinkedHashMap<>(items(manifest,"pages").getFirst()));status(400,()->TransferFormat.normalize(manifest));
        status(400,()->TransferFormat.decode("{\"format\":\"DIMPage\",\"version\":99}".getBytes()));
        try(var out=new ByteArrayOutputStream();var zip=new ZipOutputStream(out)){zip.putNextEntry(new ZipEntry("../outside.md"));zip.write("unsafe".getBytes());zip.closeEntry();zip.finish();status(400,()->TransferFormat.decode(out.toByteArray()));}
        var valid=exported(source,false,"json");try(var out=new ByteArrayOutputStream();var zip=new ZipOutputStream(out)){zip.putNextEntry(new ZipEntry("manifest.json"));zip.write(TransferFormat.JSON.writeValueAsBytes(valid));zip.closeEntry();zip.putNextEntry(new ZipEntry("pages/p.md"));zip.write("wrong-body".getBytes());zip.closeEntry();zip.finish();status(400,()->TransferFormat.decode(out.toByteArray()));}
        status(413,()->TransferFormat.decode(new byte[TransferFormat.FILE_LIMIT+1]));
    }
    @Test void vaultPolicyRequiresConsentPreservesCipherAndDropsUnboundReferences() {
        var source=user();var target=user();var manifest=fixture(source);String ref=UUID.randomUUID().toString();
        var capsule=Map.of("version",2,"master",Map.of("kdf","PBKDF2-SHA256","iterations",600000,"salt",Base64.getEncoder().encodeToString(new byte[16]),"iv",Base64.getEncoder().encodeToString(new byte[12]),"ciphertext",Base64.getEncoder().encodeToString(new byte[48])),"recovery",Map.of("iv",Base64.getEncoder().encodeToString(new byte[12]),"ciphertext",Base64.getEncoder().encodeToString(new byte[48])),"iv",Base64.getEncoder().encodeToString(new byte[12]),"ciphertext",Base64.getEncoder().encodeToString(new byte[16]));
        data(manifest).put("vault",capsule);items(manifest,"pages").getFirst().put("vaultRefs",List.of(ref));
        for(var page:items(manifest,"pages")){page.put("owner",id(source));page.put("group","forged-deleted-group");}
        var plan=preview(target,manifest,"copy");assertEquals(1,plan.get("removedVaultRefs"));commit(target,plan);assertEquals(2,pages.allPages(id(target)).size());assertTrue(pages.allPages(id(target)).stream().allMatch(p->((List<?>)p.get("vaultRefs")).isEmpty()));
        assertEquals("FAILED",service.preview(target,Map.of("password",password,"mode","copy","manifest",manifest,"vaultPolicy","replace")).get("state"));
        var restore=service.preview(target,Map.of("password",password,"mode","copy","manifest",manifest,"vaultPolicy","replace","consent",true));assertEquals("READY",restore.get("state"));commit(target,restore);
        assertEquals(capsule,data(exported(target,true,"json")).get("vault"));assertTrue(pages.allPages(id(target)).stream().anyMatch(p->List.of(ref).equals(p.get("vaultRefs"))));
    }
    @Test void mixedPoliciesPreserveSkippedOriginalsAndRemapCopiedDependencies(){
        var owner=user();var manifest=fixture(owner);items(manifest,"pages").stream().filter(p->"p".equals(p.get("id"))).findFirst().orElseThrow().put("title","교체할 부모");
        var decisions=Map.of("spaces",Map.of("s","skip"),"pages",Map.of("p","replace","c","copy"),"tasks",Map.of("t","copy"),"events",Map.of("e","skip"));
        var plan=service.preview(owner,Map.of("password",password,"manifest",manifest,"mode","replace","decisions",decisions));assertEquals("READY",plan.get("state"),plan.toString());assertEquals("부모",pages.read(id(owner),"p").get("title"));assertEquals(2,count("dim_pages",id(owner)));
        var applied=commit(owner,plan);assertEquals(applied,commit(owner,plan));assertEquals(2,((Number)TransferFormat.object(applied.get("pagesAndSpaces")).get("created")).intValue()+((Number)TransferFormat.object(applied.get("tasks")).get("created")).intValue());assertEquals(1,TransferFormat.object(applied.get("pagesAndSpaces")).get("skipped"));assertEquals(1,TransferFormat.object(applied.get("events")).get("skipped"));
        assertEquals(3,count("dim_pages",id(owner)));assertEquals("교체할 부모",pages.read(id(owner),"p").get("title"));var restored=exported(owner,false,"json");var child=items(restored,"pages").stream().filter(p->!Set.of("p","c").contains(p.get("id"))).findFirst().orElseThrow();assertEquals("p",child.get("parent"));assertTrue(child.get("body").toString().contains("[부모](/?page=p)"));assertTrue(items(restored,"tasks").stream().anyMatch(t->child.get("id").equals(t.get("page"))));assertEquals("c",items(restored,"events").getFirst().get("page"));
    }
    @Test void mixedInvalidChoicesAndGraphsRollbackAndPreparedChoicesCannotBypassCas(){
        var owner=user();var manifest=fixture(owner);var before=exported(owner,false,"json");
        for(var choices:List.of(Map.of("pages",Map.of("absent","copy")),Map.of("pages",Map.of("p","unknown")),Map.of("vault",Map.of("x","replace")),Map.of("spaces",Map.of("s","copy"),"pages",Map.of("p","skip","c","copy")))){var plan=service.preview(owner,Map.of("password",password,"manifest",manifest,"mode","replace","decisions",choices));assertEquals("FAILED",plan.get("state"));assertEquals(2,count("dim_pages",id(owner)));assertEquals("부모",pages.read(id(owner),"p").get("title"));}
        var plan=service.preview(owner,Map.of("password",password,"manifest",manifest,"mode","skip","decisions",Map.of("pages",Map.of("c","copy"),"tasks",Map.of("t","copy"))));assertEquals("READY",plan.get("state"),plan.toString());pages.patch(id(owner),"p",Map.of("revision",1,"title","확정 전 다른 변경"));status(409,()->commit(owner,plan));assertEquals(2,count("dim_pages",id(owner)));
    }
    @Test void followingRangeRoundTripsWithoutDuplicatingEarlierOccurrences(){
        var source=user();fixture(source);calendar.patch(id(source),"e",Map.of("revision",2,"scope","following","occurrence","2027-01-12","title","이후 구간"));var manifest=exported(source,false,"bundle");var target=user();var plan=preview(target,manifest,"copy");assertEquals("READY",plan.get("state"),plan.toString());commit(target,plan);
        var values=(List<Map<String,Object>>)calendar.calendar(id(target),"2027-01-01","2027-02-01","Asia/Seoul").get("occurrences");assertEquals(List.of("2027-01-05","2027-01-12","2027-01-19"),values.stream().map(e->e.get("occurrence")).toList());
    }

}
