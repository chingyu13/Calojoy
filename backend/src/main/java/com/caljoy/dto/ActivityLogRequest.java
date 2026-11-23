package com.caljoy.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ActivityLogRequest(

    @NotNull
    Long activityId,

    @NotNull
    @Positive
    Double detail1Value,

    @Positive
    Double detail2Value,

    @Positive
    Double caloriesBurned,

    @Size(max = 100)
    String notes,

    @NotNull
    LocalDateTime eventAt

) {
}