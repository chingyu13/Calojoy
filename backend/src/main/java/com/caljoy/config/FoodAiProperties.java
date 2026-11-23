package com.caljoy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds to {@code app.food-ai.*} in application.properties.
 * {@code record} = data class with auto constructor and getters.
 */
@ConfigurationProperties(prefix = "app.food-ai")
public record FoodAiProperties(
    String geminiApiKey,
    String geminiModel
) {
}
