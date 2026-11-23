package com.caljoy.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Base64;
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

class FoodVisionProviderTest {

    private static final String MODEL = "unit-test-model";
    private static final String URI = "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent";
    private static final String KEY = "unit-test-gemini-key";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final byte[] IMAGE = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

    @Test
    void realClientUsesInterceptedFactoryAndBuildsTheExpectedRequest() {
        try (ProviderTransport transport = ProviderTransport.response(
                URI, 200, envelope("{\"items\":[{\"name\":\"Rice\",\"amount\":100,\"unit\":\"g\"}]}"))) {
            FoodVision client = new FoodVision(KEY, MODEL, transport.builder(), MAPPER);
            transport.assertInstalled();
            assertEquals(List.of(new FoodVision.Item("rice", 100, "g")), client.estimate(IMAGE));
            var request = transport.verifySingleExchange();
            assertEquals(KEY, request.getHeaders().getFirst("x-goog-api-key"));
            assertEquals(MediaType.APPLICATION_JSON, request.getHeaders().getContentType());
            JsonNode payload = MAPPER.readTree(request.getBodyAsString());
            JsonNode data = payload.path("contents").path(0).path("parts").path(1).path("inline_data");
            assertEquals("image/png", data.path("mime_type").asText());
            assertEquals(Base64.getEncoder().encodeToString(IMAGE), data.path("data").asText());
            assertEquals(0, payload.path("generationConfig").path("temperature").asInt());
            assertEquals("application/json", payload.path("generationConfig").path("responseMimeType").asText());
            assertEquals(MAPPER.readTree("[\"items\"]"),
                payload.path("generationConfig").path("responseSchema").path("required"));
            transport.assertUnexpectedRequestsFailClosed();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t"})
    void usesTheDefaultModelInTheActualRequestUri(String model) {
        String defaultUri = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent";
        try (ProviderTransport transport = ProviderTransport.response(defaultUri, 200, envelope("{\"items\":[]}"))) {
            FoodVision client = new FoodVision(KEY, model, transport.builder(), MAPPER);
            transport.assertInstalled();
            assertEquals(List.of(), client.estimate(IMAGE));
            transport.verifySingleExchange();
        }
    }

    @Test
    void normalisesValidItemsAndSkipsInvalidRows() {
        String text = """
            {"items":[
              {"name":" Rice!!! ","amount":12.6},
              {"name":" ORANGE  JUICE ","amount":5000.6,"unit":" ML "},
              {"name":"olive-oil","amount":0.5,"unit":"oz"},
              {"name":"","amount":10},
              {"amount":10},
              {"name":"missing amount"},
              {"name":"zero","amount":0},
              {"name":"negative","amount":-2},
              {"name":"rounds zero","amount":0.49},
              null
            ]}
            """;
        assertEquals(List.of(
            new FoodVision.Item("rice", 13, "g"),
            new FoodVision.Item("orange juice", 5000, "ml"),
            new FoodVision.Item("olive-oil", 1, "g")
        ), estimate(envelope(text)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"items\":null}", "{\"items\":{}}", "{\"items\":[]}", "17"})
    void missingOrNonArrayItemsProduceAnEmptyList(String text) {
        assertEquals(List.of(), estimate(envelope(text)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void acceptsMissingOrEmptyFinishReason(boolean emptyReason) {
        var root = MAPPER.createObjectNode();
        var candidate = root.putArray("candidates").addObject();
        if (emptyReason) {
            candidate.put("finishReason", "");
        }
        candidate.putObject("content").putArray("parts").addObject().put("text", "{\"items\":[]}");
        assertEquals(List.of(), estimate(root.toString()));
    }

    @Test
    void skipsNonTextBlankAndThoughtPartsBeforeJoiningText() {
        var root = MAPPER.createObjectNode();
        var parts = root.putArray("candidates").addObject().put("finishReason", "STOP")
            .putObject("content").putArray("parts");
        parts.addObject();
        parts.addObject().put("text", 42);
        parts.addObject().put("text", "");
        parts.addObject().put("text", " \t");
        parts.addObject().put("thought", true).put("text", "ignored thought");
        parts.addObject().put("text", "{\"items\":[");
        parts.addObject().put("text", "{\"name\":\"rice\",\"amount\":1}]}");
        assertEquals(List.of(new FoodVision.Item("rice", 1, "g")), estimate(root.toString()));
    }

    @Test
    void reportsProviderBlockingBeforeReadingCandidates() {
        assertEquals("image blocked by provider: SAFETY",
            failure("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}").getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"candidates\":[]}", "{\"candidates\":{}}"})
    void rejectsMissingOrUnsupportedCandidates(String body) {
        assertEquals("no candidate: " + body, failure(body).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MAX_TOKENS", "SAFETY"})
    void rejectsNonStopFinishReasons(String reason) {
        var root = MAPPER.createObjectNode();
        root.putArray("candidates").addObject().put("finishReason", reason);
        assertEquals("generation did not complete: " + reason, failure(root.toString()).getMessage());
    }

    @ParameterizedTest
    @MethodSource("envelopesWithoutText")
    void rejectsMissingEmptyAndNonTextContent(String body) {
        assertEquals("no text returned: " + body, failure(body).getMessage());
    }

    private static Stream<String> envelopesWithoutText() {
        return Stream.of(
            "{\"candidates\":[{}]}",
            "{\"candidates\":[{\"content\":{\"parts\":[]}}]}",
            "{\"candidates\":[{\"content\":{\"parts\":[{}, {\"text\":42}, {\"text\":\" \"}]}}]}"
        );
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
            FoodVision client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimate(IMAGE));
            assertEquals("HTTP " + status + ": provider unavailable", error.getMessage());
            transport.verifySingleExchange();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsEmptyOrNullSuccessBodies(boolean nullBody) {
        try (ProviderTransport transport = nullBody
                ? ProviderTransport.nullBody(URI, 200) : ProviderTransport.response(URI, 200, "")) {
            FoodVision client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimate(IMAGE));
            assertEquals("no candidate: ", error.getMessage());
            transport.verifySingleExchange();
        }
    }

    @Test
    void preservesTheTransportFailureCause() {
        IOException cause = new IOException("simulated connection failure");
        try (ProviderTransport transport = ProviderTransport.failure(URI, cause)) {
            FoodVision client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimate(IMAGE));
            assertTrue(error.getMessage().startsWith("request failed: "));
            assertTrue(error.getMessage().contains(cause.getMessage()));
            assertInstanceOf(ResourceAccessException.class, error.getCause());
            assertSame(cause, error.getCause().getCause());
            transport.verifySingleExchange();
        }
    }

    private static FoodVision client(ProviderTransport transport) {
        FoodVision client = new FoodVision(KEY, MODEL, transport.builder(), MAPPER);
        transport.assertInstalled();
        return client;
    }

    private static List<FoodVision.Item> estimate(String body) {
        try (ProviderTransport transport = ProviderTransport.response(URI, 200, body)) {
            List<FoodVision.Item> result = client(transport).estimate(IMAGE);
            transport.verifySingleExchange();
            return result;
        }
    }

    private static FoodVision.Failed failure(String body) {
        try (ProviderTransport transport = ProviderTransport.response(URI, 200, body)) {
            FoodVision client = client(transport);
            FoodVision.Failed error = assertThrows(FoodVision.Failed.class, () -> client.estimate(IMAGE));
            transport.verifySingleExchange();
            return error;
        }
    }

    private static String envelope(String text) {
        var root = MAPPER.createObjectNode();
        var candidate = root.putArray("candidates").addObject().put("finishReason", "STOP");
        candidate.putObject("content").putArray("parts").addObject().put("text", text);
        return root.toString();
    }
}
