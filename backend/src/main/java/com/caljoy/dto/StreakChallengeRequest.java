package com.caljoy.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StreakChallengeRequest(

    @NotNull
    @Positive
    Long appStreakTarget

) {}