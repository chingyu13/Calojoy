package com.caljoy.nutrition;

import static org.junit.jupiter.api.Assertions.*;
import static com.caljoy.nutrition.FoodAiTransport.*;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.caljoy.config.FoodAiProperties;
import com.caljoy.dto.FoodEstimateItemRequest;
import com.caljoy.dto.FoodEstimateItemResponse;
import com.caljoy.dto.FoodEstimateResponse;
import com.caljoy.service.FoodAiService;
import tools.jackson.databind.ObjectMapper;

class FoodAiServiceTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
    private static final List<FoodEstimateItemRequest> APPLE = List.of(new FoodEstimateItemRequest("apple", 100.0, "g"));

    @Test void textFiltersInvalidRowsNormalisesQuantitiesAndAggregatesPartialOutOfOrderResults() throws Exception {
        String nutrition = """
            {"items":[{"index":1,"kcal":150,"protein_g":10.1,"carbs_g":12,"fat_g":5},
                      {"index":0,"kcal":52,"protein_g":0.3,"carbs_g":14,"fat_g":0.2}]}
            """;
        try (FoodAiTransport transport = new FoodAiTransport(Reply.ok(GEMINI, gemini(nutrition)))) {
            FoodAiService service = service(transport);
            FoodEstimateResponse response = service.estimateCalories(Arrays.asList(
                null, new FoodEstimateItemRequest(null, 10.0, "g"),
                new FoodEstimateItemRequest("  ", 10.0, "g"),
                new FoodEstimateItemRequest("missing amount", null, "g"),
                new FoodEstimateItemRequest("rounds to zero", 0.49, "g"),
                new FoodEstimateItemRequest("negative", -10.0, "g"),
                new FoodEstimateItemRequest(" Apple ", 100.6, null),
                new FoodEstimateItemRequest("Milk", 249.5, "ML"),
                new FoodEstimateItemRequest("Bread", 10.0, "oz")));
            assertEquals(new FoodEstimateResponse(List.of(
                new FoodEstimateItemResponse("Apple", 101, "g", "101g", 52, 0.3, 14, 0.2),
                new FoodEstimateItemResponse("Milk", 250, "ml", "250ml", 150, 10.1, 12, 5),
                new FoodEstimateItemResponse("Bread", 10, "g", "10g", 0, 0, 0, 0)), 202), response);
            transport.verifyComplete();
            String prompt = JSON.readTree(transport.requests().get(0).getBodyAsString())
                .path("contents").path(0).path("parts").path(0).path("text").asText();
            assertEquals(JSON.readTree("""
                [{"index":0,"name":"Apple","amount":101,"unit":"g"},
                 {"index":1,"name":"Milk","amount":250,"unit":"ml"},
                 {"index":2,"name":"Bread","amount":10,"unit":"g"}]
                """), JSON.readTree(prompt.substring(prompt.lastIndexOf("Items:\n") + 7)));
            transport.assertExtraRequestsRejected();
        }
    }

    @Test void imageRecognitionFeedsNormalisedItemsToNutritionAndReturnsExactMeal() {
        try (FoodAiTransport transport = new FoodAiTransport(
            Reply.ok(GEMINI, gemini("""
                {"items":[{"name":" RICE!! ","amount":120.4,"unit":"g"},
                          {"name":" Milk ","amount":150.5,"unit":" ML "}]}
                """)),
            Reply.ok(GEMINI, gemini("""
                {"items":[{"index":0,"kcal":156,"protein_g":3,"carbs_g":34,"fat_g":0.4},
                          {"index":1,"kcal":93,"protein_g":5,"carbs_g":7,"fat_g":5}]}
                """)))) {
            FoodEstimateResponse response = service(transport).analyseImage(PNG);
            assertEquals(new FoodEstimateResponse(List.of(
                new FoodEstimateItemResponse("rice", 120, "g", "120g", 156, 3, 34, 0.4),
                new FoodEstimateItemResponse("milk", 151, "ml", "151ml", 93, 5, 7, 5)), 249), response);
            transport.verifyComplete();
            String nutritionRequest = transport.requests().get(1).getBodyAsString();
            assertTrue(nutritionRequest.contains("rice"));
            assertTrue(nutritionRequest.contains("151"));
        }
    }

    static Stream<Arguments> invalidItems() {
        return Stream.of(Arguments.of((Object) null), Arguments.of(List.of()),
            Arguments.of(Arrays.asList(null, new FoodEstimateItemRequest("  ", 100.0, "g"))),
            Arguments.of(List.of(new FoodEstimateItemRequest("apple", 0.49, "g"))));
    }
    @ParameterizedTest @MethodSource("invalidItems")
    void invalidTextIsBadRequestWithoutAnyProviderRequest(List<FoodEstimateItemRequest> items) {
        try (FoodAiTransport transport = new FoodAiTransport()) {
            FoodAiService service = service(transport);
            assertStatus(400, "At least one valid food item is required.", () -> service.estimateCalories(items));
            transport.verifyComplete();
        }
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void missingOrEmptyImageIsBadRequestWithoutProviderAccess(boolean missing) {
        try (FoodAiTransport transport = new FoodAiTransport()) {
            FoodAiService service = service(transport);
            assertStatus(400, "Image is empty.", () -> service.analyseImage(missing ? null : new byte[0]));
            transport.verifyComplete();
        }
    }
    @Test void unsupportedAndOversizedImagesAreRejectedBeforeHttp() {
        try (FoodAiTransport transport = new FoodAiTransport()) {
            FoodAiService service = service(transport);
            assertStatus(422, "the true file type is not within the allowed type: png,jpg,webp,gif,heic",
                () -> service.analyseImage(new byte[] {1, 2, 3}));
            assertStatus(422, "image is too large", () -> service.analyseImage(new byte[8 * 1024 * 1024 + 1]));
            transport.verifyComplete();
        }
    }
    @Test void imageWithNoFoodDoesNotCallNutritionProvider() {
        try (FoodAiTransport transport = new FoodAiTransport(Reply.ok(GEMINI, gemini("{\"items\":[]}")))) {
            FoodAiService service = service(transport);
            assertStatus(422, "No recognisable food was found in that photo.", () -> service.analyseImage(PNG));
            transport.verifyComplete();
        }
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void zeroNutritionProducesTheEndpointSpecificUnprocessableReason(boolean image) {
        Reply zero = Reply.ok(GEMINI, gemini("{\"items\":[]}"));
        Reply[] replies = image ? new Reply[] {Reply.ok(GEMINI, gemini("{\"items\":[{\"name\":\"apple\",\"amount\":100}]}")), zero}
            : new Reply[] {zero};
        try (FoodAiTransport transport = new FoodAiTransport(replies)) {
            FoodAiService service = service(transport);
            assertStatus(422, image ? "No recognisable food was found in that photo." : "No recognised food items were found.",
                () -> { if (image) service.analyseImage(PNG); else service.estimateCalories(APPLE); });
            transport.verifyComplete();
        }
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void providerHttpFailureRetainsReasonAndCauseWithoutASecondRequest(boolean image) {
        try (FoodAiTransport transport = new FoodAiTransport(new Reply(GEMINI, 429, "quota exhausted", null))) {
            FoodAiService service = service(transport);
            ResponseStatusException failure = assertStatus(422, "HTTP 429: quota exhausted",
                () -> { if (image) service.analyseImage(PNG); else service.estimateCalories(APPLE); });
            assertInstanceOf(FoodVision.Failed.class, failure.getCause());
            transport.verifyComplete();
        }
    }
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void unexpectedProviderFailureMapsTo500WithOriginalCause(boolean image) {
        IllegalStateException broken = new IllegalStateException("transport unexpectedly failed");
        try (FoodAiTransport transport = new FoodAiTransport(new Reply(GEMINI, 200, "", broken))) {
            FoodAiService service = service(transport);
            ResponseStatusException failure = assertStatus(500, "Food analysis failed. Please try again.",
                () -> { if (image) service.analyseImage(PNG); else service.estimateCalories(APPLE); });
            assertSame(broken, failure.getCause());
            transport.verifyComplete();
        }
    }
    @Test void malformedNutritionJsonIsUnprocessableAndNotSilentlyAccepted() {
        try (FoodAiTransport transport = new FoodAiTransport(Reply.ok(GEMINI, gemini("not-json")))) {
            FoodAiService service = service(transport);
            ResponseStatusException failure = assertStatus(422, "model did not return valid JSON: not-json",
                () -> service.estimateCalories(APPLE));
            assertInstanceOf(FoodVision.Failed.class, failure.getCause());
            transport.verifyComplete();
        }
    }
    @Test void missingApiKeyAnswer503NamingTheKeyInsteadOfFailingStartup() {
        FoodAiService service = new FoodAiService(new FoodAiProperties(null, "m"),
            org.springframework.web.client.RestClient.builder(), JSON);
        assertStatus(503, "Food AI isn't configured: set your own GEMINI_API_KEY in backend/.env and restart the backend.",
            () -> service.estimateCalories(APPLE));
        assertStatus(503, "Food AI isn't configured: set your own GEMINI_API_KEY in backend/.env and restart the backend.",
            () -> service.analyseImage(PNG));
    }
    private static FoodAiService service(FoodAiTransport transport) {
        FoodAiService service = new FoodAiService(new FoodAiProperties("unit-test-gemini", "test-model"),
            transport.builder(), JSON);
        transport.assertInstalled();
        return service;
    }
    private static String gemini(String text) {
        var root = JSON.createObjectNode();
        root.putArray("candidates").addObject().put("finishReason", "STOP")
            .putObject("content").putArray("parts").addObject().put("text", text);
        return root.toString();
    }
    private static ResponseStatusException assertStatus(int status, String reason, org.junit.jupiter.api.function.Executable operation) {
        ResponseStatusException error = assertThrows(ResponseStatusException.class, operation);
        assertEquals(status, error.getStatusCode().value());
        assertEquals(reason, error.getReason());
        return error;
    }
}
