    package com.caljoy.competition;

    import org.springframework.scheduling.annotation.Scheduled;
    import org.springframework.stereotype.Component;

    import com.caljoy.service.CompetitionService;

    @Component
    public class CompetitionScheduler {

        private final CompetitionService competitionService;

        public CompetitionScheduler(
                CompetitionService competitionService) {
            this.competitionService = competitionService;
        }

        // Every Monday at midnight.
        @Scheduled(
            cron = "0 0 0 * * MON",
            zone = "Australia/Sydney"
        )
        public void generateWeeklyGroups() {
            competitionService.generateWeeklyGroups();
        }
    }