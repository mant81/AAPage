package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RequestMetricsTest {
    @Test void separatesExpectedConflictAndDenialAndRetainsNoIdentities(){
        var metrics=new RequestMetrics();metrics.record("PATCH","/api/pages/PRIVATE-PAGE-ID",200,12000000);metrics.record("PATCH","/api/pages/PRIVATE-PAGE-ID",409,1000000);metrics.record("PATCH","/api/pages/PRIVATE-PAGE-ID",403,1000000);metrics.record("PATCH","/api/pages/PRIVATE-PAGE-ID",503,1000000);
        var result=metrics.snapshot();assertEquals(1L,result.get("pageSaves"));assertEquals(1L,result.get("pageConflicts"));assertEquals(1L,result.get("pageDenied"));assertEquals(1L,result.get("pageSaveErrors"));assertEquals(.5,result.get("saveAttemptSuccessRatio"));assertEquals(12L,result.get("saveResponseP95Ms"));assertFalse(result.toString().contains("PRIVATE-PAGE-ID"));
    }
    @Test void boundsLatencyWindowAndStartsWithoutAnInventedSuccessRatio(){
        var metrics=new RequestMetrics();assertNull(metrics.snapshot().get("saveAttemptSuccessRatio"));for(int i=0;i<1200;i++)metrics.record("PATCH","/api/pages/p",200,i*1000000L);
        assertEquals(1000,metrics.snapshot().get("latencySamples"));assertEquals(1149L,metrics.snapshot().get("saveResponseP95Ms"));assertEquals(1200L,metrics.snapshot().get("pageSaves"));
    }
}
