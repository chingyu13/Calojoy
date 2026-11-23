package com.caljoy.dto;

/** One estimated food line. {@code quantity} is a display string like "120g". */
public record FoodEstimateItemResponse(
    String name,
    int amount,
    String unit,
    String quantity,
    int calories,
    double proteinG,
    double carbsG,
    double fatG
) {
}
