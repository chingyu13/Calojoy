package com.caljoy.nutrition;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

import com.caljoy.nutrition.FoodCalories.Nutrition;

import tools.jackson.databind.ObjectMapper;

class FoodCaloriesTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n"})
    void rejectsInvalidApiKeysBeforeUsingDependencies(String key) {
        RestClient.Builder builder = mock(RestClient.Builder.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FoodCalories(key, null, builder, mapper)
        );
        assertEquals("apiKey required", error.getMessage());
        verifyNoInteractions(builder, mapper);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t", "unit-test-model"})
    void acceptsOmittedBlankAndExplicitModelsWithoutUsingTransport(String model) {
        RestClient transport = forbiddenTransport();
        FoodCalories calories = assertDoesNotThrow(() -> calories(model, transport));
        assertNotNull(calories);
        verifyNoInteractions(transport);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void returnsNoEstimatesForMissingOrEmptyItemsWithoutUsingTransport(List<FoodVision.Item> items) {
        RestClient transport = forbiddenTransport();
        FoodCalories calories = calories("unit-test-model", transport);
        assertEquals(List.of(), calories.estimateList(items));
        verifyNoInteractions(transport);
    }

    @Test
    void nullNutritionBecomesZero() {
        assertEquals(Nutrition.ZERO, FoodCalories.clamp(null, 100));
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0})
    void nonPositiveCaloriesDiscardTheEntireNutritionEstimate(int calories) {
        assertEquals(
            Nutrition.ZERO,
            FoodCalories.clamp(new Nutrition(calories, 10, 20, 30), 100)
        );
    }

    @Test
    void preservesAlreadyValidNutritionValues() {
        Nutrition nutrition = new Nutrition(250, 12.3, 25.4, 3.2);
        assertEquals(nutrition, FoodCalories.clamp(nutrition, 100));
    }

    @ParameterizedTest
    @CsvSource({
        "1, 10, 9",
        "25, 226, 225",
        "100, 899, 899",
        "100, 900, 900",
        "100, 901, 900",
        "150, 2000, 1350"
    })
    void capsCaloriesAtNineHundredPerHundredUnits(int amount, int calories, int expectedCalories) {
        assertEquals(
            new Nutrition(expectedCalories, 0, 0, 0),
            FoodCalories.clamp(new Nutrition(calories, 0, 0, 0), amount)
        );
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1.0, 0.0})
    void nonFiniteAndNonPositiveMacrosBecomeZero(double grams) {
        assertEquals(
            new Nutrition(100, 0, 0, 0),
            FoodCalories.clamp(new Nutrition(100, grams, grams, grams), 100)
        );
    }

    @Test
    void capsAndRoundsEachMacroIndependently() {
        assertEquals(
            new Nutrition(200, 50, 12.3, 0.1),
            FoodCalories.clamp(new Nutrition(200, 123.4, 12.34, 0.05), 50)
        );
    }

    @ParameterizedTest
    @CsvSource({"1.24, 1.2", "1.25, 1.3", "1.26, 1.3"})
    void roundsMacrosToOneDecimalAtTheHalfStep(double grams, double expected) {
        assertEquals(
            new Nutrition(100, expected, expected, expected),
            FoodCalories.clamp(new Nutrition(100, grams, grams, grams), 100)
        );
    }

    @Test
    void zeroPortionClampsCaloriesAndMacrosToZero() {
        assertEquals(Nutrition.ZERO, FoodCalories.clamp(new Nutrition(100, 1, 2, 3), 0));
    }

    private static FoodCalories calories(String model, RestClient transport) {
        RestClient.Builder builder = mock(RestClient.Builder.class, RETURNS_SELF);
        when(builder.clone()).thenReturn(builder);
        when(builder.build()).thenReturn(transport);
        return new FoodCalories("unit-test-key", model, builder, new ObjectMapper());
    }

    private static RestClient forbiddenTransport() {
        RestClient transport = mock(RestClient.class);
        doThrow(new AssertionError("Provider HTTP is forbidden in pure logic tests"))
            .when(transport).post();
        return transport;
    }
}
