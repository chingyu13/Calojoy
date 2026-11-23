package com.caljoy.dto;

import com.caljoy.model.enums.QuestAction;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// targetSql: blank sends to everyone with a profile, otherwise a SELECT returning user ids
public record QuestRequest(
    @NotNull QuestAction action,
    @NotNull @Positive @Max(100) Double points,
    @NotNull @Min(1) @Max(1440) Integer minutes,
    String targetSql
) {}
