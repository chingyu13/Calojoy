package com.caljoy.maintenance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MaintenanceJobTest {
    @ParameterizedTest
    @CsvSource({
        "daily-cleanup,2026-11-16T16:00:00Z,true",
        "daily-cleanup,2026-11-16T17:00:00Z,false",
        "daily-cleanup,2026-07-12T16:00:00Z,false",
        "daily-cleanup,2026-07-12T17:00:00Z,true",
        "weekly-groups,2026-11-15T13:00:00Z,true",
        "weekly-groups,2026-11-15T14:00:00Z,false",
        "weekly-groups,2026-07-12T13:00:00Z,false",
        "weekly-groups,2026-07-12T14:00:00Z,true",
        "weekly-groups,2026-07-13T14:00:00Z,false"
    })
    void onlyStartsAtTheIntendedSydneyHour(String name, String time, boolean due) {
        assertEquals(due, MaintenanceJob.named(name).isDue(Instant.parse(time)));
    }
}
