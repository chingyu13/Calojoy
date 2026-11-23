package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import com.caljoy.service.InvitationScheduler;
import com.caljoy.service.InvitationService;

class InvitationSchedulerTest {
    @Test void dailyRunDeletesExpiredPhotos() throws Exception {
        InvitationService service = mock(InvitationService.class);
        new InvitationScheduler(service).deleteExpiredPhotos();
        verify(service).deleteExpiredPhotos();

        Scheduled scheduled = InvitationScheduler.class.getMethod("deleteExpiredPhotos").getAnnotation(Scheduled.class);
        assertEquals("0 0 3 * * *", scheduled.cron());
        assertEquals("Australia/Sydney", scheduled.zone());
    }
}
