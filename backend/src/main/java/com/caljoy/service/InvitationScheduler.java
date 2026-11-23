package com.caljoy.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class InvitationScheduler {

    private final InvitationService invitationService;

    public InvitationScheduler(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    // Every day at 3 am: drop photos older than the 7-day feed.
    @Scheduled(cron = "0 0 3 * * *", zone = "Australia/Sydney")
    public void deleteExpiredPhotos() {
        invitationService.deleteExpiredPhotos();
    }
}
