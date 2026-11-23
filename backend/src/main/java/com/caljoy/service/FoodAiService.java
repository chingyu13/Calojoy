package com.caljoy.service;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.ObjectMapper;

import com.caljoy.config.FoodAiProperties;
import com.caljoy.dto.FoodEstimateItemRequest;
import com.caljoy.dto.FoodEstimateItemResponse;
import com.caljoy.dto.FoodEstimateResponse;
import com.caljoy.nutrition.FoodCalories;
import com.caljoy.nutrition.FoodVision;

/** Orchestrates Gemini vision and nutrition estimates for the /food APIs. */
@Service
public class FoodAiService {

    private static final Logger log = LoggerFactory.getLogger(FoodAiService.class);

    private static final String MISSING_KEY =
        "Food AI isn't configured: set your own GEMINI_API_KEY in backend/.env and restart the backend.";

    // Both clients are null when GEMINI_API_KEY is unset; the rest of the app can still start.
    private final FoodCalories calories;
    private final FoodVision vision;

    public FoodAiService(
            FoodAiProperties properties,
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper) {
        String key = properties.geminiApiKey();
        if (key == null || key.isBlank()) {
            calories = null;
            vision = null;
            log.warn(MISSING_KEY);
            return;
        }
        calories = new FoodCalories(key, properties.geminiModel(), restClientBuilder, objectMapper);
        vision = new FoodVision(key, properties.geminiModel(), restClientBuilder, objectMapper);
    }

    private void requireKey() {
        if (calories == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, MISSING_KEY);
        }
    }

    public FoodEstimateResponse estimateCalories(List<FoodEstimateItemRequest> rawItems) {
        List<FoodVision.Item> items = parseItems(rawItems);
        if (items.isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "At least one valid food item is required."
            );
        }
        requireKey();

        try {
            List<FoodCalories.Nutrition> estimates = calories.estimateList(items);
            // true when every kcal is 0 → nothing useful was recognised
            if (estimates.stream().noneMatch(value -> value.calories() > 0)) {
                throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "No recognised food items were found."
                );
            }
            return mealResponse(items, estimates);
        } catch (FoodVision.Failed error) {
            throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                error.getMessage(),
                error
            );
        } catch (ResponseStatusException error) {
            throw error; // already has the right HTTP status — do not wrap again
        } catch (Exception error) {
            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Food analysis failed. Please try again.",
                error
            );
        }
    }

    public FoodEstimateResponse analyseImage(byte[] image) {
        if (image == null || image.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image is empty.");
        }
        requireKey();

        try {
            List<FoodVision.Item> items = vision.estimate(image);
            List<FoodCalories.Nutrition> estimates = items.isEmpty() ? List.of() : calories.estimateList(items);
            if (items.isEmpty() || estimates.stream().noneMatch(value -> value.calories() > 0)) {
                throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "No recognisable food was found in that photo."
                );
            }
            return mealResponse(items, estimates);
        } catch (FoodVision.Failed | IllegalArgumentException error) {
            throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                error.getMessage(),
                error
            );
        } catch (ResponseStatusException error) {
            throw error;
        } catch (Exception error) {
            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Food analysis failed. Please try again.",
                error
            );
        }
    }

    /** Drop blank / invalid rows from the JSON request. */
    private static List<FoodVision.Item> parseItems(List<FoodEstimateItemRequest> rawItems) {
        List<FoodVision.Item> items = new ArrayList<>();
        if (rawItems == null) {
            return items;
        }
        for (FoodEstimateItemRequest raw : rawItems) {
            if (raw == null) {
                continue;
            }
            String name = raw.name() == null ? "" : raw.name().trim();
            int amount = (int) Math.round(raw.amount() == null ? 0 : raw.amount());
            // Only "ml" is treated as liquid; everything else becomes "g"
            String unit = "ml".equalsIgnoreCase(raw.unit() == null ? "g" : raw.unit()) ? "ml" : "g";
            if (!name.isEmpty() && amount > 0) {
                items.add(new FoodVision.Item(name, amount, unit));
            }
        }
        return items;
    }

    /** Zip items with their nutrition estimates and sum meal calories. */
    private static FoodEstimateResponse mealResponse(
            List<FoodVision.Item> items,
            List<FoodCalories.Nutrition> estimates) {
        List<FoodEstimateItemResponse> output = new ArrayList<>(items.size());
        int total = 0;
        for (int index = 0; index < items.size(); index++) {
            FoodVision.Item item = items.get(index);
            FoodCalories.Nutrition nutrition = index < estimates.size()
                ? estimates.get(index)
                : FoodCalories.Nutrition.ZERO;
            total += nutrition.calories();
            output.add(new FoodEstimateItemResponse(
                item.name(),
                item.amount(),
                item.unit(),
                item.quantity(),
                nutrition.calories(),
                nutrition.proteinG(),
                nutrition.carbsG(),
                nutrition.fatG()
            ));
        }
        return new FoodEstimateResponse(output, total);
    }
}
