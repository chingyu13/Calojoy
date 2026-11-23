package com.caljoy.dto;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record FoodLogRequest(
    @NotNull
    LocalDateTime eventAt,

    LocalDateTime deletedAt,

    @NotEmpty(message = "At least one food item is required.")
    List<@Valid FoodLogItemRequest> foodLogItems
) {
}
