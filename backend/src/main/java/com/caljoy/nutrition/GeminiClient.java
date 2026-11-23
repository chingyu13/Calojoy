package com.caljoy.nutrition;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

final class GeminiClient {
    private final RestClient http;
    private final ObjectMapper mapper;
    private final String apiKey, model, endpoint;

    GeminiClient(String apiKey, String model, RestClient.Builder restClientBuilder, ObjectMapper mapper,
            Duration readTimeout) {
        if (apiKey == null || apiKey.isBlank()) throw new IllegalArgumentException("apiKey required");
        this.apiKey = apiKey;
        this.model = model == null || model.isBlank() ? "gemini-3.1-flash-lite" : model;
        this.endpoint = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";
        this.mapper = mapper;
        this.http = buildClient(restClientBuilder, readTimeout);
    }

    /** Build an HTTP client with connect + read timeouts so calls cannot hang forever. */
    private static RestClient buildClient(RestClient.Builder restClientBuilder, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(readTimeout);
        return restClientBuilder.clone().requestFactory(factory).build();
    }

    String generate(ObjectNode request, String blockedInput) {
        return modelText(post(request.toString()), blockedInput);
    }

    /** POST to Gemini once; fail immediately on non-200. */
    private String post(String body) {
        try {
            var result = http.post()
                    .uri(endpoint.formatted(model))
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-goog-api-key", apiKey)
                    .body(body)
                    .exchange((request, response) -> {
                        String responseBody = response.getBody() == null
                                ? ""
                                : new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        return new StatusBody(response.getStatusCode().value(), responseBody);
                    });
            if (result.status() == 200) return result.body();
            throw new FoodVision.Failed("HTTP " + result.status() + ": " + FoodVision.cut(result.body()));
        } catch (RestClientException e) {
            throw new FoodVision.Failed("request failed: " + e.getMessage(), e);
        }
    }

    private record StatusBody(int status, String body) {}

    /** Pull the model text out of Gemini's response envelope. */
    private String modelText(String body, String blockedInput) {
        try {
            JsonNode root = mapper.readTree(body);
            JsonNode error = root.path("error").path("message");
            if (error.isTextual()) throw new FoodVision.Failed(error.asText());

            JsonNode blocked = root.path("promptFeedback").path("blockReason");
            if (!blocked.isMissingNode()) throw new FoodVision.Failed(blockedInput + " blocked by provider: " + blocked.asText());

            JsonNode c = root.path("candidates").path(0);
            if (c.isMissingNode()) throw new FoodVision.Failed("no candidate: " + FoodVision.cut(body));

            String finish = c.path("finishReason").asText("");
            // STOP = finished normally; anything else (MAX_TOKENS, SAFETY, ...) is a failure
            if (!finish.isEmpty() && !"STOP".equals(finish))
                throw new FoodVision.Failed("generation did not complete: " + finish);

            StringBuilder result = new StringBuilder();
            for (JsonNode part : c.path("content").path("parts")) {
                JsonNode text = part.path("text");
                if (!part.path("thought").asBoolean(false) && text.isTextual()) {
                    result.append(text.asText());
                }
            }
            if (!result.toString().isBlank()) return result.toString();
            throw new FoodVision.Failed("no text returned: " + FoodVision.cut(body));
        } catch (tools.jackson.core.JacksonException e) {
            throw new FoodVision.Failed("unparseable response envelope", e);
        }
    }
}
