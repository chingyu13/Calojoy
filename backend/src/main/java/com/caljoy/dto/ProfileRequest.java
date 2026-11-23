package com.caljoy.dto;

import java.time.LocalDate;

import com.caljoy.model.enums.Gender;
import com.caljoy.model.enums.NutritionGoal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

public record ProfileRequest(
    @NotBlank @Size(max = 100) String name,
    @Size(max = 25) String username,
    // Optional: blank or null clears it
    @Size(max = 30) String mobile,
    @NotNull Gender bioGender,
    @NotNull @Past LocalDate dateOfBirth,
    @NotNull @DecimalMin("0.01") @DecimalMax("250.00") Double heightCm,
    @NotNull @DecimalMin("0.01") @DecimalMax("250.00") Double weightKg,
    @NotNull Long cityId,
    // Optional: null keeps the user's current goal
    NutritionGoal goal
) {}
