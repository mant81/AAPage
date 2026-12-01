package com.dimpage;

import java.time.Clock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class TransferCleanup {
    private final TransferMapper mapper;private final Clock clock;
    public TransferCleanup(TransferMapper mapper,Clock clock){this.mapper=mapper;this.clock=clock;}
    @Scheduled(fixedDelay=60000,initialDelay=60000)
    @Transactional
    public void expire(){mapper.expire(clock.millis());mapper.prune(clock.millis()-7L*24*60*60*1000);}
}
