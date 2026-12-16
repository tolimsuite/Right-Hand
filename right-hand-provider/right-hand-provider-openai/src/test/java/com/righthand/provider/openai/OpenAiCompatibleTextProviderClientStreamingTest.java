package com.righthand.provider.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.righthand.provider.core.text.StreamingTextProviderClient.DeltaListener;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OpenAiCompatibleTextProviderClientStreamingTest {
    @Test
    void streamsChunksIncrementallyAndReturnsAccumulatedContent() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> accept = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        CountDownLatch firstDeltaReceived = new CountDownLatch(1);
        AtomicBoolean firstDeltaObservedBeforeSecondChunk = new AtomicBoolean();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            accept.set(exchange.getRequestHeaders().getFirst("Accept"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, ": keep-alive");
                writeEvent(body, "data: {\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\"}}]}");
                writeEvent(body, "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"Hel\"}}]}");
                try {
                    firstDeltaObservedBeforeSecondChunk.set(firstDeltaReceived.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IOException(exception);
                }
                writeEvent(body, "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"lo \"}}]}");
                writeEvent(body, "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"world\"}}]}");
                writeEvent(body, "data: {\"choices\":[]}");
                writeEvent(body, "data: [DONE]");
            }
        });
        server.start();
        try {
            OpenAiCompatibleTextProviderClient client = new OpenAiCompatibleTextProviderClient();
            List<String> deltas = new CopyOnWriteArrayList<>();
            DeltaListener listener = delta -> {
                deltas.add(delta);
                if ("Hel".equals(delta)) {
                    firstDeltaReceived.countDown();
                }
            };
            TextProviderResult result = client.stream(
                    new TextProviderRequest(
                            "openai",
                            "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/",
                            "test-api-key",
                            "gpt-text-test",
                            List.of(new TextProviderMessage("user", "Hi"))),
                    listener);

            assertThat(deltas).containsExactly("Hel", "lo ", "world");
            assertThat(result.content()).isEqualTo("Hello world");
            assertThat(firstDeltaObservedBeforeSecondChunk).isTrue();
            assertThat(authorization.get()).isEqualTo("Bearer test-api-key");
            assertThat(accept.get()).contains("text/event-stream");
            assertThat(requestBody.get())
                    .contains("\"model\":\"gpt-text-test\"")
                    .contains("\"stream\":true")
                    .contains("\"role\":\"user\"")
                    .contains("\"content\":\"Hi\"");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsHttpFailureWithoutLeakingResponseBodyOrApiKey() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            byte[] response = "{\"error\":\"secret-response-body\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            OpenAiCompatibleTextProviderClient client = new OpenAiCompatibleTextProviderClient();
            TextProviderRequest request = new TextProviderRequest(
                    "openai",
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    "super-secret-api-key",
                    "gpt-text-test",
                    List.of(new TextProviderMessage("user", "Hi")));
            List<String> deltas = new CopyOnWriteArrayList<>();

            assertThatThrownBy(() -> client.stream(request, deltas::add))
                    .isInstanceOfSatisfying(TextProviderException.class, exception -> {
                        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
                        assertThat(exception.getMessage()).isEqualTo("Text provider request failed (HTTP 500).");
                        assertThat(exception.getMessage())
                                .doesNotContain("secret-response-body")
                                .doesNotContain("super-secret-api-key");
                    });
            assertThat(deltas).isEmpty();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsStreamEndingWithoutDoneWithoutLeakingContent() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"content\":\"partial-secret-text\"}}]}");
            }
        });
        server.start();
        try {
            OpenAiCompatibleTextProviderClient client = new OpenAiCompatibleTextProviderClient();
            TextProviderRequest request = new TextProviderRequest(
                    "openai",
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    "super-secret-api-key",
                    "gpt-text-test",
                    List.of(new TextProviderMessage("user", "Hi")));
            List<String> deltas = new CopyOnWriteArrayList<>();

            assertThatThrownBy(() -> client.stream(request, deltas::add))
                    .isInstanceOfSatisfying(TextProviderException.class, exception -> {
                        assertThat(exception.code()).isEqualTo("PROVIDER_STREAM_INTERRUPTED");
                        assertThat(exception.getMessage())
                                .isEqualTo("Text provider stream ended before completion.")
                                .doesNotContain("partial-secret-text")
                                .doesNotContain("super-secret-api-key");
                    });
            assertThat(deltas).containsExactly("partial-secret-text");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsErrorPayloadInSuccessfulStreamWithoutLeakingDetails() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"error\":{\"message\":\"secret-error-detail\"}}");
            }
        });
        server.start();
        try {
            OpenAiCompatibleTextProviderClient client = new OpenAiCompatibleTextProviderClient();
            TextProviderRequest request = new TextProviderRequest(
                    "openai",
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    "super-secret-api-key",
                    "gpt-text-test",
                    List.of(new TextProviderMessage("user", "Hi")));

            assertThatThrownBy(() -> client.stream(request, delta -> { }))
                    .isInstanceOfSatisfying(TextProviderException.class, exception -> {
                        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
                        assertThat(exception.getMessage())
                                .isEqualTo("Text provider request failed (stream error).")
                                .doesNotContain("secret-error-detail");
                    });
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsMalformedStreamPayloadWithoutLeakingContent() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: not-json-secret");
            }
        });
        server.start();
        try {
            OpenAiCompatibleTextProviderClient client = new OpenAiCompatibleTextProviderClient();
            TextProviderRequest request = new TextProviderRequest(
                    "openai",
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    "super-secret-api-key",
                    "gpt-text-test",
                    List.of(new TextProviderMessage("user", "Hi")));

            assertThatThrownBy(() -> client.stream(request, delta -> { }))
                    .isInstanceOfSatisfying(TextProviderException.class, exception -> {
                        assertThat(exception.code()).isEqualTo("PROVIDER_INVALID_RESPONSE");
                        assertThat(exception.getMessage())
                                .isEqualTo("Text provider returned an invalid streaming response.")
                                .doesNotContain("not-json-secret");
                    });
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsCompletedStreamWithoutContent() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}");
                writeEvent(body, "data: [DONE]");
            }
        });
        server.start();
        try {
            OpenAiCompatibleTextProviderClient client = new OpenAiCompatibleTextProviderClient();
            TextProviderRequest request = new TextProviderRequest(
                    "openai",
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    "test-api-key",
                    "gpt-text-test",
                    List.of(new TextProviderMessage("user", "Hi")));

            assertThatThrownBy(() -> client.stream(request, delta -> { }))
                    .isInstanceOfSatisfying(TextProviderException.class, exception -> {
                        assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
                        assertThat(exception.getMessage()).isEqualTo("Text provider returned no content.");
                    });
        } finally {
            server.stop(0);
        }
    }

    private static void writeEvent(OutputStream body, String event) throws IOException {
        body.write((event + "\n\n").getBytes(StandardCharsets.UTF_8));
        body.flush();
    }
}
