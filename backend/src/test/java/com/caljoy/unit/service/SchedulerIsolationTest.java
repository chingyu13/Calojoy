package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.Trigger;
import com.caljoy.support.SchedulerIsolation.InertScheduler;

class SchedulerIsolationTest {
    @Test void registeringAlreadyDueTriggerDoesNotInvokeItsRunnable() {
        InertScheduler scheduler = new InertScheduler();
        AtomicBoolean executed = new AtomicBoolean();
        Trigger alreadyDue = context -> Instant.EPOCH;
        assertNotNull(scheduler.schedule(() -> executed.set(true), alreadyDue));
        assertEquals(java.util.List.of(alreadyDue), scheduler.registeredTriggers());
        assertFalse(executed.get());
        assertThrows(AssertionError.class, () -> scheduler.schedule(() -> {}, Instant.EPOCH));
        assertThrows(AssertionError.class, () -> scheduler.scheduleAtFixedRate(() -> {}, Duration.ofDays(1)));
        assertThrows(AssertionError.class, () -> scheduler.scheduleWithFixedDelay(() -> {}, Duration.ofDays(1)));
    }
}
