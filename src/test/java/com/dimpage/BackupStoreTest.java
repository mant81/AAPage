package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class BackupStoreTest {
    @TempDir Path directory;
    final AdminDomainTest.MutableClock clock=new AdminDomainTest.MutableClock();
    BackupStore store;Path key,root;
    @BeforeEach void setup()throws Exception{key=directory.resolve("key");BackupStore.createKey(key);root=directory.resolve("store");BackupStore.initialize(root);store=new BackupStore(root,key,clock);}
    @Test void encryptsAndAuthenticatesContentAndRejectsWrongKeyOrTampering()throws Exception{
        String secret="private-db-content-DO-NOT-LOG-0123456789";
        var first=store.write("12","FULL",out->out.writeUTF(secret));var second=store.write("12","FULL",out->out.writeUTF(secret));
        assertNotEquals(first.sha256(),second.sha256());assertFalse(new String(Files.readAllBytes(root.resolve(first.id()+".dimbak")),java.nio.charset.StandardCharsets.ISO_8859_1).contains(secret));assertEquals(secret,store.readVerified(first.id(),in->in.readUTF()));
        Path wrong=directory.resolve("wrong");BackupStore.createKey(wrong);assertThrows(BackupStore.Failure.class,()->new BackupStore(root,wrong,clock).verify(first.id(),true));
        Path path=root.resolve(first.id()+".dimbak");byte[] value=Files.readAllBytes(path);value[value.length-1]^=1;Files.write(path,value);assertThrows(BackupStore.Failure.class,()->store.verify(first.id(),true));assertTrue(Files.exists(root.resolve(second.id()+".dimbak")));
    }
    @Test void authenticatedAgeControlsExpiryAndPruningRequiresUnchangedPlan()throws Exception{
        var artifact=store.write("12","FULL",out->out.writeUTF("fixture"));var initial=store.prunePlan();assertEquals(0,initial.candidates().size());Files.setLastModifiedTime(root.resolve(artifact.id()+".dimbak"),FileTime.from(Instant.EPOCH));assertEquals(0,store.prunePlan().candidates().size());
        clock.advance(35*86400-1);store.verify(artifact.id(),true);clock.advance(1);assertThrows(BackupStore.Failure.class,()->store.verify(artifact.id(),true));assertThrows(BackupStore.Failure.class,()->store.prune(initial.digest()));assertTrue(Files.exists(root.resolve(artifact.id()+".dimbak")));
        Files.writeString(root.resolve("operator-note.txt"),"keep");var plan=store.prunePlan();assertEquals(List.of(artifact.id()),plan.candidates());assertEquals(1,store.prune(plan.digest()));assertEquals("keep",Files.readString(root.resolve("operator-note.txt")));
    }
    @Test void refusesSymlinksUnknownArchivesAndOpenKeyPermissionsBeforeDeleting()throws Exception{
        var artifact=store.write("12","FULL",out->out.writeUTF("fixture"));clock.advance(35*86400);Path other=directory.resolve("other");Files.writeString(other,"unique-operator-content");Path link=root.resolve(UUID.randomUUID()+".dimbak");Files.createSymbolicLink(link,other);assertThrows(BackupStore.Failure.class,store::prunePlan);assertTrue(Files.exists(root.resolve(artifact.id()+".dimbak")));assertEquals("unique-operator-content",Files.readString(other));
        Files.setPosixFilePermissions(key,PosixFilePermissions.fromString("rw-r--r--"));assertThrows(BackupStore.Failure.class,()->new BackupStore(root,key,clock));assertThrows(Exception.class,()->BackupStore.initialize(root));assertThrows(Exception.class,()->BackupStore.createKey(key));
    }
    @Test void failedSnapshotNeverPublishesACompletedArtifact()throws Exception{
        assertThrows(Exception.class,()->store.write("12","FULL",out->{out.writeUTF("private partial");throw new java.io.IOException("fixture failure");}));try(var files=Files.list(root)){assertEquals(0,files.filter(p->p.toString().endsWith(".dimbak")||p.toString().endsWith(".partial")).count());}
    }
}
