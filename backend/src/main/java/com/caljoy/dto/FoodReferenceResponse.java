package com.caljoy.dto;


import com.caljoy.model.FoodReference;

public record FoodReferenceResponse(
    Long id,
    String name,
    Double kcalPer100g,
    Double proteinGPer100g,
    Double carbsGPer100g,
    Double fatGPer100g,
    String source
) {
    public static FoodReferenceResponse from(FoodReference food) {
        return new FoodReferenceResponse(
            food.getId(),
            food.getFoodName(),
            food.getKcalPer100g(),
            food.getProteinGPer100g(),
            food.getCarbsGPer100g(),
            food.getFatGPer100g(),
            food.getSource()
        );
    }
}
