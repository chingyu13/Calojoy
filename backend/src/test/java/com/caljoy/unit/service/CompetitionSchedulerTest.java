package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.scheduling.support.SimpleTriggerContext;
import com.caljoy.competition.CompetitionScheduler;
import com.caljoy.service.CompetitionService;

class CompetitionSchedulerTest {
    @Test void explicitInvocationDelegatesOnceAndDoesNotHideServiceFailure() {
        CompetitionService service = mock(CompetitionService.class);
        CompetitionScheduler scheduler = new CompetitionScheduler(service);
        scheduler.generateWeeklyGroups();
        verify(service).generateWeeklyGroups();
        verifyNoMoreInteractions(service);
        IllegalStateException broken = new IllegalStateException("storage unavailable");
        doThrow(broken).when(service).generateWeeklyGroups();
        assertSame(broken, assertThrows(IllegalStateException.class, scheduler::generateWeeklyGroups));
    }
    @Test void cronUsesMondayMidnightSydneyAcrossStandardAndDaylightTime() throws Exception {
        Scheduled scheduled = CompetitionScheduler.class.getMethod("generateWeeklyGroups").getAnnotation(Scheduled.class);
        assertEquals("0 0 0 * * MON", scheduled.cron());
        assertEquals("Australia/Sydney", scheduled.zone());
        CronTrigger cron = new CronTrigger(scheduled.cron(), ZoneId.of(scheduled.zone()));
        assertEquals(Instant.parse("2026-07-05T14:00:00Z"), cron.nextExecution(new SimpleTriggerContext(
            Clock.fixed(Instant.parse("2026-07-05T13:59:59Z"), ZoneOffset.UTC))));
        assertEquals(Instant.parse("2026-10-04T13:00:00Z"), cron.nextExecution(new SimpleTriggerContext(
            Clock.fixed(Instant.parse("2026-10-04T12:59:59Z"), ZoneOffset.UTC))));
    }
}
