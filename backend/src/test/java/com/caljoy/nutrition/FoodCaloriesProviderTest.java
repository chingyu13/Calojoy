package com.caljoy.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class FoodCaloriesProviderTest {

    private static final String URI = "https://generativelanguage.googleapis.com/v1beta/models/unit-test-model:generateContent";
    private static final String KEY = "unit-test-gemini-key";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<FoodVision.Item> ITEMS = List.of(new FoodVision.Item("rice", 100, "g"));

    @Test
    void realClientUsesInterceptedFactoryAndBuildsTheExpectedRequest() {
        String nutrition = """
            {"items":[{"index":0,"kcal":130,"protein_g":2.5,"carbs_g":28,"fat_g":0.3}]}
            """;
        try (ProviderTransport transport = ProviderTransport.response(URI, 200, envelope(nutrition))) {
            FoodCalories client = new FoodCalories(KEY, "unit-test-model", transport.builder(), MAPPER);
            transport.assertInstalled();
            assertEquals(List.of(new FoodCalories.Nutrition(130, 2.5, 28, 0.3)), client.estimateList(ITEMS));
            var request = transport.verifySingleExchange();
            assertEquals(KEY, request.getHeaders().getFirst("x-goog-api-key"));
            assertEquals(MediaType.APPLICATION_JSON, request.getHeaders().getContentType());
            JsonNode payload = MAPPER.readTree(request.getBodyAsString());
            assertEquals("user", payload.path("contents").path(0).path("role").asText());
            JsonNode config = payload.path("generationConfig");
            assertEquals("application/json", config.path("responseMimeType").asText());
            JsonNode schema = config.path("responseJsonSchema");
            assertFalse(schema.path("additionalProperties").asBoolean(true));
            assertEquals(MAPPER.readTree("[\"items\"]"), schema.path("required"));
            assertEquals(MAPPER.readTree("[\"index\",\"kcal\",\"protein_g\",\"carbs_g\",\"fat_g\"]"),
                schema.path("properties").path("items").path("items").path("required"));
            String text = payload.path("contents").path(0).path("parts").path(0).path("text").asText();
            JsonNode submitted = MAPPER.readTree(text.substring(text.indexOf("\nItems:\n") + 8));
            assertEquals(MAPPER.readTree("[{\"index\":0,\"name\":\"rice\",\"amount\":100,\"unit\":\"g\"}]"), submitted);
            transport.assertUnexpectedRequestsFailClosed();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t"})
    void usesTheDefaultModelInTheActualRequest(String model) {
        String defaultUri = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent";
        try (ProviderTransport transport = ProviderTransport.response(defaultUri, 200, envelope("{\"items\":[]}"))) {
            FoodCalories client = new FoodCalories(KEY, model, transport.builder(), MAPPER);
            transport.assertInstalled();
            assertEquals(List.of(FoodCalories.Nutrition.ZERO), client.estimateList(ITEMS));
            transport.verifySingleExchange();
        }
    }

    @Test
    void concatenatesOutputTextWhileSkippingThoughtsAndNonTextParts() {
        var root = MAPPER.createObjectNode();
        var parts = root.putArray("candidates").addObject().put("finishReason", "STOP")
            .putObject("content").putArray("parts");
        parts.addObject().put("thought", true).put("text", "ignored");
        parts.addObject().put("text", 42);
        parts.addObject().put("text", "{\"items\":[");
        parts.addObject().put("text", "{\"index\":0,\"kcal\":130}]}");
        assertEquals(List.of(new FoodCalories.Nutrition(130, 0, 0, 0)), estimate(root.toString()));
    }

    @Test
    void joinsByIndexAndPreservesInputOrderWhileIgnoringMissingAndExtraIndexes() {
        List<FoodVision.Item> items = List.of(
            new FoodVision.Item("rice", 100, "g"),
            new FoodVision.Item("milk", 250, "ml"),
            new FoodVision.Item("water", 200, "ml")
        );
        String text = """
            {"items":[
              {"index":1,"kcal":125,"protein_g":8,"carbs_g":12,"fat_g":5},
              {"index":"0","kcal":9999},
              {"kcal":9999},
              {"index":0,"kcal":200},
              {"index":0,"kcal":130.4,"protein_g":2.54,"carbs_g":28.04,"fat_g":0.34},
              {"index":9,"kcal":9999}
            ]}
            """;
        try (ProviderTransport transport = ProviderTransport.response(URI, 200, envelope(text))) {
            FoodCalories client = client(transport);
            assertEquals(List.of(
                new FoodCalories.Nutrition(130, 2.5, 28, 0.3),
                new FoodCalories.Nutrition(125, 8, 12, 5),
                FoodCalories.Nutrition.ZERO
            ), client.estimateList(items));
            transport.verifySingleExchange();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"items\":null}", "{\"items\":{}}", "{\"items\":[]}", "null"})
    void missingOrNonArrayEstimatesProduceZeroForEachInput(String modelText) {
        assertEquals(List.of(FoodCalories.Nutrition.ZERO), estimate(envelope(modelText)));
    }

    @Test
    void missingNutritionFieldsUseZeroDefaults() {
        assertEquals(List.of(FoodCalories.Nutrition.ZERO), estimate(envelope("{\"items\":[{\"index\":0}]}")));
    }

    @ParameterizedTest
    @MethodSource("envelopesWithoutText")
    void rejectsEnvelopesWithoutUsableText(String body) {
        assertEquals("no text returned: " + body, failure(body).getMessage());
    }

    private static Stream<String> envelopesWithoutText() {
        return Stream.of(
            "{\"candidates\":[{}]}",
            "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[]}}]}"
        );
    }

    @Test
    void propagatesAProviderErrorMessage() {
        assertEquals("quota exhausted", failure("{\"error\":{\"message\":\"quota exhausted\"}}").getMessage());
    }

    @Test
    void reportsIncompleteGenerationWhenNoTextWasReturned() {
        assertEquals("generation did not complete: MAX_TOKENS",
            failure("{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}").getMessage());
    }

    @Test
    void wrapsMalformedProviderEnvelope() {
        FoodVision.Failed error = failure("{");
        assertEquals("unparseable response envelope", error.getMessage());
        assertInstanceOf(JacksonException.class, error.getCause());
    }

    @Test
    void wrapsMalformedModelJsonSeparatelyFromTheEnvelope() {
        FoodVision.Failed error = failure(envelope("{"));
        assertEquals("model did not return valid JSON: {", error.getMessage());
        assertInstanceOf(JacksonException.class, error.getCause());
    }

    @ParameterizedTest
    @ValueSource(ints = {201, 429, 503})
    void rejectsEveryNon200Status(int status) {
        try (ProviderTransport transport = ProviderTransport.response(URI, status, "provider unavailable")) {
            FoodCalories client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimateList(ITEMS));
            assertEquals("HTTP " + status + ": provider unavailable", error.getMessage());
            transport.verifySingleExchange();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsEmptyOrNullSuccessBodies(boolean nullBody) {
        try (ProviderTransport transport = nullBody
                ? ProviderTransport.nullBody(URI, 200) : ProviderTransport.response(URI, 200, "")) {
            FoodCalories client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimateList(ITEMS));
            assertEquals("no candidate: ", error.getMessage());
            transport.verifySingleExchange();
        }
    }

    @Test
    void preservesTheTransportFailureCause() {
        IOException cause = new IOException("simulated connection failure");
        try (ProviderTransport transport = ProviderTransport.failure(URI, cause)) {
            FoodCalories client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimateList(ITEMS));
            assertTrue(error.getMessage().startsWith("request failed: "));
            assertTrue(error.getMessage().contains(cause.getMessage()));
            assertInstanceOf(ResourceAccessException.class, error.getCause());
            assertSame(cause, error.getCause().getCause());
            transport.verifySingleExchange();
        }
    }

    private static FoodCalories client(ProviderTransport transport) {
        FoodCalories client = new FoodCalories(KEY, "unit-test-model", transport.builder(), MAPPER);
        transport.assertInstalled();
        return client;
    }

    private static List<FoodCalories.Nutrition> estimate(String body) {
        try (ProviderTransport transport = ProviderTransport.response(URI, 200, body)) {
            List<FoodCalories.Nutrition> result = client(transport).estimateList(ITEMS);
            transport.verifySingleExchange();
            return result;
        }
    }

    private static FoodVision.Failed failure(String body) {
        try (ProviderTransport transport = ProviderTransport.response(URI, 200, body)) {
            FoodCalories client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimateList(ITEMS));
            transport.verifySingleExchange();
            return error;
        }
    }

    private static String envelope(String text) {
        var root = MAPPER.createObjectNode();
        root.putArray("candidates").addObject().put("finishReason", "STOP")
            .putObject("content").putArray("parts").addObject().put("text", text);
        return root.toString();
    }
}
