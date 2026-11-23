package com.caljoy.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** POST /food/calories request body. */
public record FoodEstimateRequest(
    @NotEmpty @Size(max = 50) List<@NotNull @Valid FoodEstimateItemRequest> items
) {
}
