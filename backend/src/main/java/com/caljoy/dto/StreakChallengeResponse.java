package com.caljoy.dto;

import java.time.LocalDate;

import com.caljoy.model.StreakChallenge;
import com.caljoy.model.enums.StreakChallengeStatus;

public record StreakChallengeResponse(
    Long id,
    LocalDate startedAt,
    LocalDate appLastActiveDate,
    Long appStreakTarget,
    StreakChallengeStatus status,
    LocalDate completedAt
) {

    public static StreakChallengeResponse from(
            StreakChallenge streakChallenge) {

        return new StreakChallengeResponse(
            streakChallenge.getId(),
            streakChallenge.getStartedAt(),
            streakChallenge.getAppLastActiveDate(),
            streakChallenge.getAppStreakTarget(),
            streakChallenge.getStatus(),
            streakChallenge.getCompletedAt()
        );
    }
}
