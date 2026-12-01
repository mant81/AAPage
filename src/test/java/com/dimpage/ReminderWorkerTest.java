package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ReminderWorkerTest {
    final Clock clock=Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"),ZoneOffset.UTC);
    final ReminderDelivery delivery=mock(ReminderDelivery.class);
    final ReminderMapper mapper=mock(ReminderMapper.class);
    final OperationMonitor monitor=new OperationMonitor(clock);
    Map<String,Object> job(String id){return Map.of("owner","fixture-owner","id",id);}

    @Test void scansPlanningOnceAndHonorsBatchBudgetWithoutDroppingNextRun() {
        when(mapper.owners()).thenReturn(List.of("fixture-owner"));
        when(mapper.due(anyLong())).thenReturn(List.of(job("a")),List.of(job("b")),List.of(job("c")),List.of());
        var worker=new ReminderWorker(delivery,mapper,clock,monitor,2);worker.run();
        verify(delivery).refresh("fixture-owner");verify(delivery).deliver("fixture-owner","a");verify(delivery).deliver("fixture-owner","b");
        verify(delivery,never()).deliver("fixture-owner","c");verify(mapper,times(2)).due(anyLong());
        worker.run();verify(delivery).deliver("fixture-owner","c");assertEquals(2L,monitor.worker().get("runs"));assertEquals(0L,monitor.worker().get("failedRuns"));
    }
    @Test void stopsOnEmptyBatchAndNeverInventsDeliveries() {
        when(mapper.owners()).thenReturn(List.of());when(mapper.due(anyLong())).thenReturn(List.of());
        new ReminderWorker(delivery,mapper,clock,monitor,100).run();verify(mapper).due(anyLong());verifyNoInteractions(delivery);
    }
    @Test void recordsFailureAndAvoidsBusyLoopWhenRetryStateCannotBeWritten() {
        when(mapper.owners()).thenReturn(List.of());when(mapper.due(anyLong())).thenReturn(List.of(job("stuck")));
        doThrow(new IllegalStateException("fixture delivery failure")).when(delivery).deliver("fixture-owner","stuck");
        doThrow(new IllegalStateException("fixture retry failure")).when(delivery).failed("fixture-owner","stuck");
        new ReminderWorker(delivery,mapper,clock,monitor,100).run();
        verify(mapper,times(2)).due(anyLong());verify(delivery).deliver("fixture-owner","stuck");verify(delivery).failed("fixture-owner","stuck");assertEquals(1L,monitor.worker().get("failedRuns"));
    }
    @Test void rejectsUnboundedOrDisabledBudgets() {
        for(int invalid:new int[]{Integer.MIN_VALUE,0,101,Integer.MAX_VALUE})
            assertThrows(IllegalArgumentException.class,()->new ReminderWorker(delivery,mapper,clock,monitor,invalid));
    }
}
