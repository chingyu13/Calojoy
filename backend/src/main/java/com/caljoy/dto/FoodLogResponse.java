package com.caljoy.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.caljoy.model.FoodLog;

public record FoodLogResponse(
    Long id,
    LocalDateTime eventAt,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    LocalDateTime deletedAt,
    List<FoodLogItemResponse> foodLogItems,
    String totalCalories
) {

    public static FoodLogResponse from(FoodLog foodLog) {

        List<FoodLogItemResponse> items = foodLog.getItems()
            .stream()
            .map(FoodLogItemResponse::from)
            .toList();

        double totalCalories = foodLog.getItems()
            .stream()
            .mapToDouble(item -> item.getCalories())
            .sum();

        return new FoodLogResponse(
            foodLog.getId(),
            foodLog.getEventAt(),
            foodLog.getCreatedAt(),
            foodLog.getUpdatedAt(),
            foodLog.getDeletedAt(),
            items,
            String.valueOf(totalCalories)
        );
    }
}