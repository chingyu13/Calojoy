package com.caljoy.unit.controller;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.caljoy.dto.FoodLogItemResponse;
import com.caljoy.dto.NutritionTargetResponse;
import com.caljoy.dto.ProfileResponse;
import com.caljoy.model.FoodLogItem;
import com.caljoy.model.FoodReference;
import com.caljoy.model.Location;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.enums.Gender;
import com.caljoy.model.enums.NutritionSource;

class ResponseMappingTest {

    @Test
    void profileResponseReturnsNullForNullUser() {
        assertNull(ProfileResponse.from(null));
    }

    @Test
    void profileResponseReturnsNullWhenProfileNameIsMissing() {
        User user = new User();

        assertNull(ProfileResponse.from(user));
    }

    @Test
    void profileResponseMapsFullyPopulatedProfile() {
        LocalDate dateOfBirth = LocalDate.of(1990, 1, 15);
        LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 10, 0);
        LocalDateTime updatedAt = LocalDateTime.of(2026, 1, 2, 11, 0);
        LocalDateTime calculatedAt = LocalDateTime.of(2026, 1, 2, 12, 0);
        Location city = new Location();
        city.setCityId(10L);
        city.setCountry("Australia");
        city.setCity("Sydney");
        city.setTimezone("Australia/Sydney");
        NutritionTarget target = nutritionTarget(calculatedAt);
        User user = new User();
        user.setName("Test User");
        user.setUsername("test-user");
        user.setMobile("0400000000");
        user.setBioGender(Gender.FEMALE);
        user.setDateOfBirth(dateOfBirth);
        user.setHeightCm(165.0);
        user.setWeightKg(60.0);
        user.setCity(city);
        user.setCreatedAt(createdAt);
        user.setUpdatedAt(updatedAt);
        user.setNutritionTarget(target);

        ProfileResponse response = ProfileResponse.from(user);

        assertAll(
            () -> assertEquals("Test User", response.name()),
            () -> assertEquals("test-user", response.username()),
            () -> assertEquals("0400000000", response.mobile()),
            () -> assertEquals(Gender.FEMALE, response.bioGender()),
            () -> assertEquals(dateOfBirth, response.dateOfBirth()),
            () -> assertEquals(165.0, response.heightCm()),
            () -> assertEquals(60.0, response.weightKg()),
            () -> assertEquals(10L, response.city().cityId()),
            () -> assertEquals("Australia", response.city().country()),
            () -> assertEquals("Sydney", response.city().city()),
            () -> assertEquals("Australia/Sydney", response.city().timezone()),
            () -> assertEquals(createdAt, response.createdAt()),
            () -> assertEquals(updatedAt, response.updatedAt()),
            () -> assertEquals(calculatedAt, response.nutritionTarget().calculatedAt()),
            () -> assertEquals(
                1500.0,
                response.nutritionTarget().dailyCalorieIntakeTargetKcal()
            )
        );
    }

    @Test
    void nutritionTargetResponseReturnsNullForNullTarget() {
        assertNull(NutritionTargetResponse.from(null));
    }

    @Test
    void nutritionTargetResponseMapsAllCalculatedValues() {
        LocalDateTime calculatedAt = LocalDateTime.of(2026, 2, 3, 9, 30);
        NutritionTarget target = nutritionTarget(calculatedAt);

        NutritionTargetResponse response = NutritionTargetResponse.from(target);

        assertAll(
            () -> assertEquals(calculatedAt, response.calculatedAt()),
            () -> assertEquals(1050.0, response.weeklyCalorieBurnTargetKcal()),
            () -> assertEquals(1500.0, response.dailyCalorieIntakeTargetKcal()),
            () -> assertEquals(48.0, response.dailyProteinG()),
            () -> assertEquals(207.5, response.dailyCarbsG()),
            () -> assertEquals(50.0, response.dailyFatG())
        );
    }

    @Test
    void foodLogItemResponseUsesReferenceIdForReferencedItem() {
        FoodReference reference = new FoodReference();
        reference.setId(25L);
        FoodLogItem item = foodLogItem();
        item.setFoodReference(reference);
        item.setNutritionSource(NutritionSource.DB);

        FoodLogItemResponse response = FoodLogItemResponse.from(item);

        assertAll(
            () -> assertEquals(100L, response.id()),
            () -> assertEquals(25L, response.foodId()),
            () -> assertEquals("Saved food snapshot", response.foodName()),
            () -> assertEquals(150.0, response.weightG()),
            () -> assertEquals(300.0, response.calories()),
            () -> assertEquals(20.0, response.proteinG()),
            () -> assertEquals(35.0, response.carbsG()),
            () -> assertEquals(8.0, response.fatG()),
            () -> assertEquals(NutritionSource.DB, response.nutritionSource())
        );
    }

    @Test
    void foodLogItemResponseLeavesReferenceIdNullForManualItem() {
        FoodLogItem item = foodLogItem();
        item.setFoodReference(null);
        item.setFoodName("Custom meal");
        item.setNutritionSource(NutritionSource.MANUAL);

        FoodLogItemResponse response = FoodLogItemResponse.from(item);

        assertAll(
            () -> assertNull(response.foodId()),
            () -> assertEquals("Custom meal", response.foodName()),
            () -> assertEquals(NutritionSource.MANUAL, response.nutritionSource())
        );
    }

    private NutritionTarget nutritionTarget(LocalDateTime calculatedAt) {
        NutritionTarget target = new NutritionTarget();
        target.setCalculatedAt(calculatedAt);
        target.setWeeklyCalorieBurnTargetKcal(1050.0);
        target.setDailyCalorieIntakeTargetKcal(1500.0);
        target.setDailyProteinG(48.0);
        target.setDailyCarbsG(207.5);
        target.setDailyFatG(50.0);
        return target;
    }

    private FoodLogItem foodLogItem() {
        FoodLogItem item = new FoodLogItem();
        item.setId(100L);
        item.setFoodName("Saved food snapshot");
        item.setWeightG(150.0);
        item.setCalories(300.0);
        item.setProteinG(20.0);
        item.setCarbsG(35.0);
        item.setFatG(8.0);
        return item;
    }
}
