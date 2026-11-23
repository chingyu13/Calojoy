package com.caljoy.dto;

import java.time.LocalDateTime;

import com.caljoy.model.NutritionTarget;

public record NutritionTargetResponse(


    LocalDateTime calculatedAt,

    Double weeklyCalorieBurnTargetKcal,

    Double dailyCalorieIntakeTargetKcal,

    Double dailyProteinG,

    Double dailyCarbsG,

    Double dailyFatG

) {

    public static NutritionTargetResponse from(NutritionTarget target) {

        if (target == null) return null;

        return new NutritionTargetResponse(


            target.getCalculatedAt(),

            target.getWeeklyCalorieBurnTargetKcal(),

            target.getDailyCalorieIntakeTargetKcal(),

            target.getDailyProteinG(),

            target.getDailyCarbsG(),

            target.getDailyFatG()

        );
    }
}

