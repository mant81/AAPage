package com.dimpage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RetentionWorker {
    private final RetentionService service; private final boolean enabled;
    public RetentionWorker(RetentionService service,@Value("${dimpage.retention.enabled:true}")boolean enabled){this.service=service;this.enabled=enabled;}
    @Scheduled(fixedDelay=60000,initialDelay=60000)
    public void run(){if(enabled)try{service.purgeDue();}catch(RuntimeException e){org.slf4j.LoggerFactory.getLogger(getClass()).error("Account retention execution failed; retry scheduled");}}
}
