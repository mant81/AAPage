package com.dimpage;

import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class OperationMonitor {
    private final Clock clock;private long lastRun=0,lastSuccess=0,runs=0,failures=0;
    public OperationMonitor(Clock clock){this.clock=clock;}
    public synchronized void workerRun(boolean success){runs++;lastRun=clock.millis();if(success)lastSuccess=lastRun;else failures++;}
    public synchronized Map<String,Object> worker(){var value=new LinkedHashMap<String,Object>();value.put("lastRun",lastRun==0?null:lastRun);value.put("lastSuccess",lastSuccess==0?null:lastSuccess);value.put("runs",runs);value.put("failedRuns",failures);return value;}
}
