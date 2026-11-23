package com.caljoy.dto;

import com.caljoy.model.enums.NutritionSource;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// Bounds follow FOOD_LOG_ITEM in docs/db/Tables_with_def.md
public record FoodLogItemRequest(
    Long foodId,

    @NotBlank
    @Size(max = 150)
    String foodName,

    @NotNull
    @Positive
    @DecimalMax("20000")
    Double weightG,

    @NotNull
    @PositiveOrZero
    @DecimalMax("20000")
    Double calories,

    @NotNull
    @PositiveOrZero
    @DecimalMax("5000")
    Double proteinG,

    @NotNull
    @PositiveOrZero
    @DecimalMax("5000")
    Double carbsG,

    @NotNull
    @PositiveOrZero
    @DecimalMax("5000")
    Double fatG,

    @NotNull
    NutritionSource nutritionSource
) {
}
