package com.caljoy.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockConstruction;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.mockito.MockedConstruction;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

/** Real RestClient, with the adapter-created factory replaced before any connection is possible. */
final class ProviderTransport implements AutoCloseable {

    private final URI expectedUri;
    private final MockedConstruction<SimpleClientHttpRequestFactory> factories;
    private MockClientHttpRequest request;
    private int executions;

    private ProviderTransport(String expectedUri, Exchange exchange) {
        this.expectedUri = URI.create(expectedUri);
        factories = mockConstruction(SimpleClientHttpRequestFactory.class, (factory, context) -> {
            doAnswer(call -> {
                URI uri = call.getArgument(0);
                HttpMethod method = call.getArgument(1);
                if (!this.expectedUri.equals(uri) || !HttpMethod.POST.equals(method) || request != null) {
                    throw new AssertionError("Unexpected provider request: " + method + " " + uri);
                }
                request = new MockClientHttpRequest(method, uri) {
                    @Override
                    protected ClientHttpResponse executeInternal() throws IOException {
                        executions++;
                        return exchange.execute();
                    }
                };
                return request;
            }).when(factory).createRequest(any(), any());
        });
    }

    static ProviderTransport response(String uri, int status, String body) {
        return new ProviderTransport(uri, () -> new MockClientHttpResponse(
            body.getBytes(StandardCharsets.UTF_8), status
        ));
    }

    static ProviderTransport nullBody(String uri, int status) {
        return new ProviderTransport(uri, () -> new MockClientHttpResponse(new byte[0], status) {
            @Override
            public InputStream getBody() {
                return null;
            }

            @Override
            public void close() {
                // The deliberately absent response stream has nothing to close.
            }
        });
    }

    static ProviderTransport failure(String uri, IOException failure) {
        return new ProviderTransport(uri, () -> { throw failure; });
    }

    RestClient.Builder builder() {
        // Retained by clone(); fails closed if the adapter stops installing its own factory.
        return RestClient.builder().requestFactory((uri, method) -> {
            throw new AssertionError("Adapter bypassed the intercepted request factory");
        });
    }

    void assertInstalled() {
        // Check interception before invoking any public method that could send a request.
        assertEquals(1, factories.constructed().size(), "Exactly one adapter-created factory must be mocked");
    }

    MockClientHttpRequest verifySingleExchange() {
        assertInstalled();
        assertNotNull(request, "The real RestClient must use the intercepted factory");
        assertEquals(1, executions, "Exactly one in-memory exchange must execute");
        assertEquals(expectedUri, request.getURI());
        assertEquals(HttpMethod.POST, request.getMethod());
        return request;
    }

    void assertUnexpectedRequestsFailClosed() {
        SimpleClientHttpRequestFactory factory = factories.constructed().get(0);
        assertThrows(AssertionError.class,
            () -> factory.createRequest(URI.create("https://unexpected.invalid/"), HttpMethod.POST));
        assertThrows(AssertionError.class, () -> factory.createRequest(expectedUri, HttpMethod.GET));
        assertThrows(AssertionError.class, () -> factory.createRequest(expectedUri, HttpMethod.POST));
        assertEquals(1, executions, "Rejected requests must never execute");
    }

    @Override
    public void close() {
        factories.close();
    }

    @FunctionalInterface
    private interface Exchange {
        ClientHttpResponse execute() throws IOException;
    }
}
