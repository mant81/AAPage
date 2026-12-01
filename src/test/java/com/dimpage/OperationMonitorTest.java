package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
class OperationMonitorTest {
    @Test void recordsRealFailuresAndSuccessAndIncludesWholeScanFailures() {
        var clock=Clock.fixed(Instant.parse("2026-11-30T00:00:00Z"),ZoneOffset.UTC);var monitor=new OperationMonitor(clock);var delivery=mock(ReminderDelivery.class);var mapper=mock(ReminderMapper.class);
        var worker=new ReminderWorker(delivery,mapper,clock,monitor,1);when(mapper.owners()).thenReturn(List.of("fixture-owner"));when(mapper.due(anyLong())).thenReturn(List.of());doThrow(new IllegalStateException("fixture")).when(delivery).refresh("fixture-owner");worker.run();
        assertEquals(1L,monitor.worker().get("failedRuns"));assertNull(monitor.worker().get("lastSuccess"));
        when(mapper.owners()).thenReturn(List.of());worker.run();assertEquals(2L,monitor.worker().get("runs"));assertEquals(clock.millis(),monitor.worker().get("lastSuccess"));
        when(mapper.owners()).thenThrow(new IllegalStateException("fixture scan failure"));assertDoesNotThrow(worker::run);assertEquals(2L,monitor.worker().get("failedRuns"));assertEquals(3L,monitor.worker().get("runs"));
    }
}
