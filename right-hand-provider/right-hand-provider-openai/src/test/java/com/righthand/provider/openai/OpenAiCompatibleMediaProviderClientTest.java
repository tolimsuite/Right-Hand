package com.righthand.provider.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.jayway.jsonpath.JsonPath;
import com.righthand.provider.core.media.MediaProviderException;
import com.righthand.provider.core.media.MediaProviderRequest;
import com.righthand.provider.core.media.MediaProviderResult;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

class OpenAiCompatibleMediaProviderClientTest {
    private static final String API_KEY = "test-media-api-key";
    private static final String SUCCESS_BODY = "{\"url\":\"https://cdn.example.test/out.mp4\",\"text\":\"Ready\","
            + "\"metadata\":{\"durationSeconds\":5},\"ignored\":\"value\"}";

    @Test
    void postsMediaGenerationRequestAndMapsResponse() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(
                "/v1/media/generations", 200, SUCCESS_BODY, authorization, contentType, requestBody);
        try {
            MediaProviderResult result = new OpenAiCompatibleMediaProviderClient().generate(
                    requestFor("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/", API_KEY));

            assertThat(result.url()).isEqualTo("https://cdn.example.test/out.mp4");
            assertThat(result.text()).isEqualTo("Ready");
            assertThat(result.metadata()).containsEntry("durationSeconds", 5);
            assertThat(authorization.get()).isEqualTo("Bearer " + API_KEY);
            assertThat(contentType.get()).startsWith("application/json");
            String body = requestBody.get();
            assertThat((String) JsonPath.read(body, "$.model")).isEqualTo("gpt-media-test");
            assertThat((String) JsonPath.read(body, "$.capability")).isEqualTo("VIDEO");
            assertThat((String) JsonPath.read(body, "$.prompt")).isEqualTo("A lighthouse");
            assertThat((String) JsonPath.read(body, "$.size")).isEqualTo("1280x720");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void omitsAuthorizationWhenApiKeyIsAbsent() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        HttpServer server = startServer(
                "/media/generations", 200, "{\"url\":\"https://cdn.example.test/out.mp3\"}",
                authorization, null, null);
        try {
            MediaProviderResult result = new OpenAiCompatibleMediaProviderClient().generate(
                    requestFor("http://127.0.0.1:" + server.getAddress().getPort(), "  "));

            assertThat(result.url()).isEqualTo("https://cdn.example.test/out.mp3");
            assertThat(result.text()).isNull();
            assertThat(result.metadata()).isEmpty();
            assertThat(authorization.get()).isNull();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rateLimitedResponseIsRetryableAndDoesNotLeakBody() throws Exception {
        MediaProviderException exception = httpFailure(429, "{\"error\":\"upstream-secret-response\"}");

        assertThat(exception.code()).isEqualTo("PROVIDER_RATE_LIMITED");
        assertThat(exception.getMessage()).isEqualTo("Media provider rate limit exceeded (HTTP 429).");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage()).doesNotContain("upstream-secret-response");
        assertThat(exception.getCause()).isInstanceOf(RestClientResponseException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {500, 502, 503})
    void serverErrorIsRetryableAndDoesNotLeakBody(int status) throws Exception {
        MediaProviderException exception = httpFailure(status, "{\"error\":\"upstream-secret-response\"}");

        assertThat(exception.code()).isEqualTo("PROVIDER_UNAVAILABLE");
        assertThat(exception.getMessage()).isEqualTo("Media provider is unavailable (HTTP " + status + ").");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage()).doesNotContain("upstream-secret-response");
        assertThat(exception.getCause()).isInstanceOf(RestClientResponseException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404})
    void clientErrorIsRejectedWithoutRetryAndDoesNotLeakBody(int status) throws Exception {
        MediaProviderException exception = httpFailure(status, "{\"error\":\"upstream-secret-response\"}");

        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_REJECTED");
        assertThat(exception.getMessage()).isEqualTo("Media provider rejected the request (HTTP " + status + ").");
        assertThat(exception.retryable()).isFalse();
        assertThat(exception.getMessage()).doesNotContain("upstream-secret-response");
        assertThat(exception.getCause()).isInstanceOf(RestClientResponseException.class);
    }

    @Test
    void malformedSuccessResponseIsInvalid() throws Exception {
        MediaProviderException exception = httpFailure(200, "not-json");

        assertThat(exception.code()).isEqualTo("PROVIDER_RESPONSE_INVALID");
        assertThat(exception.getMessage()).isEqualTo("Media provider returned an invalid response.");
        assertThat(exception.retryable()).isFalse();
    }

    @Test
    void emptyResultUrlIsRejected() throws Exception {
        MediaProviderException exception = httpFailure(200, "{\"url\":\"   \"}");

        assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
        assertThat(exception.getMessage()).isEqualTo("Media provider returned no result URL.");
        assertThat(exception.retryable()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///tmp/out.mp4", "not-a-url", "https:///missing-host"})
    void nonHttpResultUrlIsRejected(String url) throws Exception {
        MediaProviderException exception = httpFailure(200, "{\"url\":\"" + url + "\"}");

        assertThat(exception.code()).isEqualTo("PROVIDER_RESPONSE_INVALID");
        assertThat(exception.getMessage()).isEqualTo("Media provider returned an invalid result URL.");
        assertThat(exception.retryable()).isFalse();
    }

    @Test
    void connectionFailureIsRetryable() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }

        MediaProviderException exception = failureFor(
                "http://127.0.0.1:" + closedPort, API_KEY);

        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat(exception.getMessage()).isEqualTo("Media provider request failed due to a network error.");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getCause()).isInstanceOf(ResourceAccessException.class);
    }

    private static MediaProviderException httpFailure(int status, String responseBody) throws IOException {
        HttpServer server = startServer("/media/generations", status, responseBody, null, null, null);
        try {
            return failureFor("http://127.0.0.1:" + server.getAddress().getPort(), API_KEY);
        } finally {
            server.stop(0);
        }
    }

    private static MediaProviderException failureFor(String baseUrl, String apiKey) {
        Throwable thrown = catchThrowable(() -> new OpenAiCompatibleMediaProviderClient()
                .generate(requestFor(baseUrl, apiKey)));
        assertThat(thrown).isInstanceOf(MediaProviderException.class);
        return (MediaProviderException) thrown;
    }

    private static MediaProviderRequest requestFor(String baseUrl, String apiKey) {
        return new MediaProviderRequest(
                "media-provider", baseUrl, apiKey, "gpt-media-test", "VIDEO", "A lighthouse", "1280x720");
    }

    private static HttpServer startServer(
            String path,
            int status,
            String responseBody,
            AtomicReference<String> authorization,
            AtomicReference<String> contentType,
            AtomicReference<String> requestBody)
            throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, exchange -> {
            if (authorization != null) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            }
            if (contentType != null) {
                contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            }
            if (requestBody != null) {
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            }
            byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        return server;
    }
}
