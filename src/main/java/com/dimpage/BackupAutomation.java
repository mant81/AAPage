package com.dimpage;

import java.nio.file.Path;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Explicitly enabled, owner-provisioned local stores only. No key generation or recovery publication. */
@Component
public class BackupAutomation {
    private final BackupService service;private final Clock clock;private final boolean enabled;private final long interval;
    private final String keyFile,fullPath,ledgerPath;private final AtomicBoolean running=new AtomicBoolean();
    private volatile long fullAt,ledgerAt,lastAttempt,failures;private volatile String state="NOT_READY";
    public BackupAutomation(BackupService service,Clock clock,Environment environment){
        this.service=service;this.clock=clock;enabled=environment.getProperty("dimpage.backup.enabled",Boolean.class,false);
        interval=environment.getProperty("dimpage.backup.full-interval-ms",Long.class,3600000L);
        keyFile=environment.getProperty("dimpage.backup.key-file","");fullPath=environment.getProperty("dimpage.backup.full-store","");ledgerPath=environment.getProperty("dimpage.backup.ledger-store","");
        if(enabled&&(interval<60000||interval>86400000||keyFile.isBlank()||fullPath.isBlank()||ledgerPath.isBlank()))throw new IllegalArgumentException("Explicit backup stores/key and 60s through 24h full interval required");
    }
    @Scheduled(fixedDelayString="${dimpage.backup.poll-ms:60000}",initialDelayString="${dimpage.backup.initial-delay-ms:60000}")
    public void run(){
        if(!enabled||!running.compareAndSet(false,true))return;
        lastAttempt=clock.millis();state="RUNNING";
        try {
            var full=new BackupStore(Path.of(fullPath),Path.of(keyFile),clock);var ledger=new BackupStore(Path.of(ledgerPath),Path.of(keyFile),clock);
            if(full.sameIdentity(ledger))throw BackupStore.failure("Separate stores required");
            // Authenticate all existing managed files before adding or deleting artifacts.
            full.prunePlan();ledger.prunePlan();
            if(fullAt==0||clock.millis()-fullAt>=interval){var result=service.backup(full,false);fullAt=result.createdAt();}
            var result=service.backup(ledger,true);ledgerAt=result.createdAt();
            full.prune(full.prunePlan().digest());ledger.prune(ledger.prunePlan().digest());state="HEALTHY";
        }catch(Exception failure){failures++;state="FAILED";}
        finally{running.set(false);}
    }
    public Map<String,Object> status(){
        var value=new LinkedHashMap<String,Object>();String current=!enabled?"NOT_CONFIGURED":state;
        if(enabled&&"HEALTHY".equals(current)&&(clock.millis()-ledgerAt>300000||clock.millis()-fullAt>interval+300000))current="STALE";
        value.put("status",current);value.put("lastAttempt",lastAttempt==0?null:lastAttempt);value.put("lastFull",fullAt==0?null:fullAt);value.put("lastLedger",ledgerAt==0?null:ledgerAt);value.put("failedRuns",failures);value.put("retentionDays",35);return value;
    }
}
