package com.caljoy.dto;

import java.util.List;

/** Response for both /food/calories and /food/vision. */
public record FoodEstimateResponse(
    List<FoodEstimateItemResponse> items,
    int totalCalories
) {
}
