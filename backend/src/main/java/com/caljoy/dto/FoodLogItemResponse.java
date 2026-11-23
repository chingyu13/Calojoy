package com.caljoy.dto;

import com.caljoy.model.FoodLogItem;
import com.caljoy.model.enums.NutritionSource;

public record FoodLogItemResponse(
    Long id,
    Long foodId,
    String foodName,
    Double weightG,
    Double calories,
    Double proteinG,
    Double carbsG,
    Double fatG,
    NutritionSource nutritionSource
) {

    public static FoodLogItemResponse from(FoodLogItem item) {

        return new FoodLogItemResponse(
            item.getId(),
            item.getFoodReference() != null
                ? item.getFoodReference().getId()
                : null,
            item.getFoodName(),
            item.getWeightG(),
            item.getCalories(),
            item.getProteinG(),
            item.getCarbsG(),
            item.getFatG(),
            item.getNutritionSource()
        );
    }
}