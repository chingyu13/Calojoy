package com.caljoy.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** One food row from the client (amount may be a decimal). */
public record FoodEstimateItemRequest(
    @NotBlank @Size(max = 150) String name,
    // Same ceiling as FOOD_LOG_ITEM.weight_g
    @NotNull @Positive @DecimalMax("20000") Double amount,
    @Size(max = 10) String unit
) {
}
