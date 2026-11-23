package com.caljoy.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.caljoy.model.enums.Gender;
import com.caljoy.model.enums.NutritionGoal;
import com.caljoy.model.User;

public record ProfileResponse(
    String name,
    String username,
    String mobile,
    Gender bioGender,
    LocalDate dateOfBirth,
    double heightCm,
    double weightKg,
    NutritionGoal goal,
    LocationResponse city,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    NutritionTargetResponse nutritionTarget,
    String avatar
) {
    public static ProfileResponse from(User profile) {
        if (profile == null || profile.getName() == null) return null;
        return new ProfileResponse(
            profile.getName(),
            profile.getUsername(),
            profile.getMobile(),
            profile.getBioGender(),
            profile.getDateOfBirth(),
            profile.getHeightCm(),
            profile.getWeightKg(),
            NutritionGoal.orDefault(profile.getGoal()),
            LocationResponse.from(profile.getCity()),
            profile.getCreatedAt(),
            profile.getUpdatedAt(),
            NutritionTargetResponse.from(profile.getNutritionTarget()),
            profile.getAvatar()
        );
    }
}
