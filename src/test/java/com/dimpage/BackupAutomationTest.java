package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.nio.file.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

class BackupAutomationTest {
    @TempDir Path root;
    static class Time extends Clock {
        final AtomicLong now=new AtomicLong(Instant.parse("2026-12-01T00:00:00Z").toEpochMilli());
        public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return Instant.ofEpochMilli(now.get());}
    }
    MockEnvironment settings()throws Exception {
        BackupStore.createKey(root.resolve("key"));BackupStore.initialize(root.resolve("full"));BackupStore.initialize(root.resolve("ledger"));
        return new MockEnvironment().withProperty("dimpage.backup.enabled","true").withProperty("dimpage.backup.key-file",root.resolve("key").toString()).withProperty("dimpage.backup.full-store",root.resolve("full").toString()).withProperty("dimpage.backup.ledger-store",root.resolve("ledger").toString());
    }
    @Test void schedulesFullAndLedgerPrunesOnlyOwnedExpiredFilesAndExposesNoPaths()throws Exception {
        var env=settings();var clock=new Time();var service=mock(BackupService.class);
        when(service.backup(any(),anyBoolean())).thenAnswer(call->{BackupStore store=call.getArgument(0);boolean ledger=call.getArgument(1);return store.write("12",ledger?"LEDGER":"FULL",out->out.writeUTF("synthetic encrypted fixture"));});
        Files.writeString(root.resolve("full/unrelated.txt"),"keep");var automation=new BackupAutomation(service,clock,env);automation.run();
        assertEquals("HEALTHY",automation.status().get("status"));verify(service).backup(any(),eq(false));verify(service).backup(any(),eq(true));
        clock.now.addAndGet(60000);automation.run();verify(service,times(1)).backup(any(),eq(false));verify(service,times(2)).backup(any(),eq(true));
        clock.now.addAndGet(301000);assertEquals("STALE",automation.status().get("status"));
        clock.now.addAndGet(36*BackupStore.DAY);automation.run();
        try(var files=Files.list(root.resolve("full"))){assertEquals(1,files.filter(p->p.toString().endsWith(".dimbak")).count());}
        try(var files=Files.list(root.resolve("ledger"))){assertEquals(1,files.filter(p->p.toString().endsWith(".dimbak")).count());}
        assertEquals("keep",Files.readString(root.resolve("full/unrelated.txt")));assertFalse(automation.status().toString().contains(root.toString()));
    }
    @Test void rejectsSameStoreAndPermissionFailuresWithoutReportingSuccess()throws Exception {
        var env=settings();env.withProperty("dimpage.backup.ledger-store",root.resolve("full").toString());var service=mock(BackupService.class);var automation=new BackupAutomation(service,new Time(),env);automation.run();
        assertEquals("FAILED",automation.status().get("status"));assertNull(automation.status().get("lastLedger"));verifyNoInteractions(service);
        env.withProperty("dimpage.backup.ledger-store",root.resolve("ledger").toString());Files.delete(root.resolve("key"));automation=new BackupAutomation(service,new Time(),env);automation.run();assertEquals("FAILED",automation.status().get("status"));verifyNoInteractions(service);
    }
    @Test void disabledConfigurationNeverTouchesFilesAndBoundsAreRequiredWhenEnabled(){
        var service=mock(BackupService.class);var disabled=new BackupAutomation(service,new Time(),new MockEnvironment());disabled.run();assertEquals("NOT_CONFIGURED",disabled.status().get("status"));verifyNoInteractions(service);
        assertThrows(IllegalArgumentException.class,()->new BackupAutomation(service,new Time(),new MockEnvironment().withProperty("dimpage.backup.enabled","true")));
    }
    @Test void overlappingRunDoesNotStartAnotherSnapshot()throws Exception {
        var env=settings();var service=mock(BackupService.class);var clock=new Time();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        when(service.backup(any(),anyBoolean())).thenAnswer(call->{entered.countDown();assertTrue(release.await(5,TimeUnit.SECONDS));BackupStore store=call.getArgument(0);return store.write("12",call.<Boolean>getArgument(1)?"LEDGER":"FULL",out->out.writeInt(1));});
        var automation=new BackupAutomation(service,clock,env);
        try(var pool=Executors.newSingleThreadExecutor()){var first=pool.submit(automation::run);assertTrue(entered.await(5,TimeUnit.SECONDS));try{automation.run();verify(service,times(1)).backup(any(),anyBoolean());}finally{release.countDown();}first.get(5,TimeUnit.SECONDS);}
        assertEquals("HEALTHY",automation.status().get("status"));
    }
}
