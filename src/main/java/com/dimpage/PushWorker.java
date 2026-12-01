package com.dimpage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
public class PushWorker {
 private final PushService service;private final boolean enabled;public PushWorker(PushService service,@Value("${dimpage.push.enabled:true}")boolean enabled){this.service=service;this.enabled=enabled;}
 @Scheduled(fixedDelay=15000,initialDelay=15000)public void run(){if(enabled)try{service.scan();service.deliver();}catch(RuntimeException failure){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Web push execution failed; in-app notifications retained");}}
}
