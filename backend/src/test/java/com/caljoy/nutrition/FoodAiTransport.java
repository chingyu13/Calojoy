package com.caljoy.nutrition;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.mockito.MockedConstruction;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

/** Two real adapters, an ordered in-memory transport; no real request factory can escape. */
final class FoodAiTransport implements AutoCloseable {
    static final String GEMINI = "https://generativelanguage.googleapis.com/v1beta/models/test-model:generateContent";
    record Reply(String uri, int status, String body, RuntimeException failure) {
        static Reply ok(String uri, String body) { return new Reply(uri, 200, body, null); }
    }
    private final Deque<Reply> remaining;
    private final int expected;
    private final List<MockClientHttpRequest> requests = new ArrayList<>();
    private final MockedConstruction<SimpleClientHttpRequestFactory> factories;
    private int executions;

    FoodAiTransport(Reply... replies) {
        remaining = new ArrayDeque<>(List.of(replies));
        expected = replies.length;
        factories = mockConstruction(SimpleClientHttpRequestFactory.class, (factory, context) -> {
            doAnswer(call -> {
                URI uri = call.getArgument(0);
                assertEquals(HttpMethod.POST, call.getArgument(1), "Unexpected HTTP method");
                assertFalse(remaining.isEmpty(), "Unplanned provider request: " + uri);
                Reply reply = remaining.peekFirst();
                assertEquals(URI.create(reply.uri()), uri, "Unexpected provider or request order");
                remaining.removeFirst();
                MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, uri) {
                    private boolean executed;
                    @Override protected ClientHttpResponse executeInternal() {
                        assertFalse(executed, "A provider request may execute only once");
                        executed = true;
                        executions++;
                        if (reply.failure() != null) throw reply.failure();
                        return new MockClientHttpResponse(reply.body().getBytes(StandardCharsets.UTF_8), reply.status());
                    }
                };
                requests.add(request);
                return request;
            }).when(factory).createRequest(any(URI.class), any(HttpMethod.class));
        });
    }
    RestClient.Builder builder() {
        return RestClient.builder().requestFactory((uri, method) -> {
            throw new AssertionError("Adapter failed to install intercepted factory: " + uri);
        });
    }
    void assertInstalled() { assertEquals(2, factories.constructed().size()); }
    List<MockClientHttpRequest> requests() { return List.copyOf(requests); }
    void verifyComplete() {
        assertInstalled();
        assertTrue(remaining.isEmpty(), "Expected provider requests were not made");
        assertEquals(expected, requests.size());
        assertEquals(expected, executions);
    }
    void assertExtraRequestsRejected() throws Exception {
        assertThrows(AssertionError.class, () -> factories.constructed().get(0)
            .createRequest(URI.create("https://unexpected.invalid/"), HttpMethod.POST));
    }
    @Override public void close() { factories.close(); }
}
