package com.righthand.provider.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

class OpenAiCompatibleImageProviderClientRetryClassificationTest {
    @ParameterizedTest
    @ValueSource(ints = {429, 500, 502, 503})
    void retryableHttpStatusIsMarkedRetryable(int status) throws Exception {
        ImageProviderException exception = generateFailure(status, "{}");

        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat(exception.getMessage()).isEqualTo("Image provider request failed (HTTP " + status + ").");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getCause()).isInstanceOf(RestClientResponseException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404})
    void nonRetryableHttpStatusIsNotMarkedRetryable(int status) throws Exception {
        ImageProviderException exception = generateFailure(status, "{}");

        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat(exception.getMessage()).isEqualTo("Image provider request failed (HTTP " + status + ").");
        assertThat(exception.retryable()).isFalse();
        assertThat(exception.getCause()).isInstanceOf(RestClientResponseException.class);
    }

    @Test
    void connectionFailureIsMarkedRetryable() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }

        ImageProviderException exception = failureFor("http://127.0.0.1:" + closedPort + "/v1");

        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getCause()).isInstanceOf(ResourceAccessException.class);
    }

    @Test
    void malformedSuccessResponseIsNotMarkedRetryable() throws Exception {
        ImageProviderException exception = generateFailure(200, "not-json");

        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat(exception.retryable()).isFalse();
        assertThat(exception.getCause()).isInstanceOf(RestClientException.class);
    }

    @Test
    void emptyImageResultIsNotMarkedRetryable() throws Exception {
        ImageProviderException exception = generateFailure(200, "{\"data\":[]}");

        assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
        assertThat(exception.retryable()).isFalse();
    }

    private static ImageProviderException generateFailure(int status, String responseBody) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/images/generations", exchange -> {
            byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            return failureFor("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
        } finally {
            server.stop(0);
        }
    }

    private static ImageProviderException failureFor(String baseUrl) {
        Throwable thrown = catchThrowable(() -> new OpenAiCompatibleImageProviderClient().generate(
                new ImageProviderRequest(
                        "openai",
                        baseUrl,
                        "test-api-key",
                        "gpt-image-test",
                        "A lighthouse",
                        "1024x1024")));
        assertThat(thrown).isInstanceOf(ImageProviderException.class);
        return (ImageProviderException) thrown;
    }
}
