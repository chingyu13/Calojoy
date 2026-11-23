package com.caljoy.model.enums;

import java.util.Arrays;
import java.util.Optional;

public enum StreakChallengeReward {

    TEN_DAY(10L, 15.0),
    TWENTY_FIVE_DAY(25L, 40.0),
    FIFTY_DAY(50L, 100.0);

    private final Long targetDays;
    private final Double xp;

    StreakChallengeReward(Long targetDays, Double xp) {
        this.targetDays = targetDays;
        this.xp = xp;
    }

    public Long getTargetDays() {
        return targetDays;
    }

    public Double getXp() {
        return xp;
    }

    public static Optional<StreakChallengeReward> fromTargetDays(
            Long targetDays) {

        return Arrays.stream(values())
            .filter(reward -> reward.targetDays.equals(targetDays))
            .findFirst();
    }
}