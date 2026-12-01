package com.caljoy.maintenance;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import com.caljoy.service.CompetitionService;
import com.caljoy.service.InvitationService;

public enum MaintenanceJob {
    DAILY_CLEANUP,
    WEEKLY_GROUPS;

    private static final Logger log = LoggerFactory.getLogger(MaintenanceJob.class);
    private static final ZoneId SYDNEY = ZoneId.of("Australia/Sydney");

    public static MaintenanceJob named(String name) {
        return switch (name) {
            case "daily-cleanup" -> DAILY_CLEANUP;
            case "weekly-groups" -> WEEKLY_GROUPS;
            default -> throw new IllegalArgumentException("Unknown maintenance job: " + name);
        };
    }

    public boolean isDue(Instant now) {
        var sydneyTime = now.atZone(SYDNEY);
        // The scheduler runs both UTC offsets. Only the intended Sydney hour starts Spring.
        return switch (this) {
            case DAILY_CLEANUP -> sydneyTime.getHour() == 3;
            case WEEKLY_GROUPS -> sydneyTime.getDayOfWeek() == DayOfWeek.MONDAY && sydneyTime.getHour() == 0;
        };
    }

    public void run(ApplicationContext context) {
        switch (this) {
            case DAILY_CLEANUP -> {
                int photos = context.getBean(InvitationService.class).deleteExpiredPhotos();
                int sessions = context.getBean(JdbcTemplate.class).update(
                    "DELETE FROM SPRING_SESSION WHERE EXPIRY_TIME < ?", System.currentTimeMillis());
                log.info("Daily cleanup completed: {} expired photos and {} expired sessions removed", photos, sessions);
            }
            case WEEKLY_GROUPS -> {
                context.getBean(CompetitionService.class).generateWeeklyGroups();
                log.info("Weekly competition group generation completed");
            }
        }
    }
}
