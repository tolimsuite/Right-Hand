package com.righthand.provider.tokenhub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.righthand.provider.core.text.StreamCancellationToken;
import com.righthand.provider.core.text.StreamingTextProviderClient.DeltaListener;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class TokenHubTextProviderClientStreamingTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void streamsContentDeltasInOrderAndIgnoresReasoningContent() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> accept = new AtomicReference<>();
        AtomicReference<String> waitTimeout = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        CountDownLatch firstDeltaReceived = new CountDownLatch(1);
        AtomicBoolean firstDeltaObservedBeforeSecondChunk = new AtomicBoolean();
        HttpServer server = startServer(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            accept.set(exchange.getRequestHeaders().getFirst("Accept"));
            waitTimeout.set(exchange.getRequestHeaders().getFirst("X-Tokenhub-Wait-Timeout"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, ": keep-alive");
                writeEvent(body, "data: {\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\"}}]}");
                writeEvent(body, "data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning_content\":\"hidden reasoning\"}}]}");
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
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            DeltaListener listener = delta -> {
                deltas.add(delta);
                if ("Hel".equals(delta)) {
                    firstDeltaReceived.countDown();
                }
            };
            TextProviderResult result = new TokenHubTextProviderClient("60s")
                    .stream(request(baseUrl(server) + "/v1/", "test-api-key"), listener);

            assertThat(deltas).containsExactly("Hel", "lo ", "world");
            assertThat(result.content()).isEqualTo("Hello world");
            assertThat(firstDeltaObservedBeforeSecondChunk).isTrue();
            assertThat(path.get()).isEqualTo("/v1/chat/completions");
            assertThat(authorization.get()).isEqualTo("Bearer test-api-key");
            assertThat(accept.get()).contains("text/event-stream");
            assertThat(waitTimeout.get()).isEqualTo("60s");
            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("model").asString()).isEqualTo("hunyuan-text-test");
            assertThat(body.get("stream").asBoolean()).isTrue();
            assertThat(body.size()).isEqualTo(3);
            assertThat(body.get("messages").size()).isEqualTo(1);
            assertThat(body.get("messages").get(0).get("role").asString()).isEqualTo("user");
            assertThat(body.get("messages").get(0).get("content").asString()).isEqualTo("Hi");
            assertThat(result.content()).doesNotContain("hidden reasoning");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void streamsTextContentPartsFromDeltas() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"content\":[{\"type\":\"text\",\"text\":\"Part one \"},{\"type\":\"text\",\"text\":\"Part two\"}]}}]}");
                writeEvent(body, "data: [DONE]");
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderResult result = new TokenHubTextProviderClient("")
                    .stream(request(baseUrl(server), "test-api-key"), deltas::add);

            assertThat(deltas).containsExactly("Part one Part two");
            assertThat(result.content()).isEqualTo("Part one Part two");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsErrorFrameInSuccessfulStream() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"content\":\"partial\"}}]}");
                writeEvent(body, "data: {\"error\":{\"message\":\"Too many requests\",\"code\":429001,\"request_id\":\"req-stream-1\",\"ignored\":\"raw-secret-body\"}}");
                writeEvent(body, "data: [DONE]");
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .stream(request(baseUrl(server), "super-secret-api-key"), deltas::add));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
            assertThat(exception.retryable()).isTrue();
            assertThat(exception.getMessage())
                    .contains("code 429001")
                    .contains("request_id req-stream-1")
                    .contains("Too many requests")
                    .doesNotContain("raw-secret-body")
                    .doesNotContain("super-secret-api-key");
            assertThat(deltas).containsExactly("partial");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsHttpFailureBeforeStreaming() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] response = "{\"error\":{\"message\":\"Account arrears\",\"code\":\"403004\",\"request_id\":\"req-balance-1\",\"ignored\":\"raw-secret-body\"}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(403, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .stream(request(baseUrl(server), "super-secret-api-key"), deltas::add));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_INSUFFICIENT_BALANCE");
            assertThat(exception.retryable()).isFalse();
            assertThat(exception.getMessage())
                    .contains("HTTP 403")
                    .contains("code 403004")
                    .contains("Account arrears")
                    .doesNotContain("raw-secret-body")
                    .doesNotContain("super-secret-api-key");
            assertThat(deltas).isEmpty();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsStreamEndingWithoutDoneWithoutLeakingContent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"content\":\"partial-secret-text\"}}]}");
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .stream(request(baseUrl(server), "super-secret-api-key"), deltas::add));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_STREAM_INTERRUPTED");
            assertThat(exception.getMessage())
                    .isEqualTo("Text provider stream ended before completion.")
                    .doesNotContain("partial-secret-text")
                    .doesNotContain("super-secret-api-key");
            assertThat(deltas).containsExactly("partial-secret-text");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsMalformedStreamFrameWithoutLeakingContent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: not-json-secret");
                writeEvent(body, "data: [DONE]");
            }
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .stream(request(baseUrl(server), "super-secret-api-key"), delta -> { }));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_INVALID_RESPONSE");
            assertThat(exception.getMessage())
                    .isEqualTo("TokenHub returned an invalid response.")
                    .doesNotContain("not-json-secret")
                    .doesNotContain("super-secret-api-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsCompletedStreamWithoutContentWhenOnlyReasoningWasReturned() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}");
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"only thinking\"}}]}");
                writeEvent(body, "data: [DONE]");
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .stream(request(baseUrl(server), "test-api-key"), deltas::add));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
            assertThat(exception.getMessage()).isEqualTo("Text provider returned no content.");
            assertThat(deltas).isEmpty();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void cancelsStreamWhenCancellationTokenIsCancelledDuringDeltaListener() throws Exception {
        CountDownLatch releaseServer = new CountDownLatch(1);
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"content\":\"Hel\"}}]}");
                try {
                    releaseServer.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IOException(exception);
                }
            }
        });
        try {
            TestCancellationToken cancellationToken = new TestCancellationToken();
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .stream(
                                    request(baseUrl(server), "test-api-key"),
                                    delta -> {
                                        deltas.add(delta);
                                        cancellationToken.cancel();
                                    },
                                    cancellationToken));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_STREAM_CANCELLED");
            assertThat(exception.getMessage()).isEqualTo("Text provider stream was cancelled.");
            assertThat(deltas).containsExactly("Hel");
        } finally {
            releaseServer.countDown();
            server.stop(0);
        }
    }

    @Test
    void treatsInterruptedThreadAsCancelledStream() {
        Thread.currentThread().interrupt();
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .stream(request("http://127.0.0.1:1", "test-api-key"), delta -> { }));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_STREAM_CANCELLED");
        } finally {
            Thread.interrupted();
        }
    }

    private static final class TestCancellationToken implements StreamCancellationToken {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final List<Closeable> actions = new CopyOnWriteArrayList<>();

        @Override
        public boolean isCancelled() {
            return cancelled.get();
        }

        @Override
        public void onCancel(Closeable action) {
            actions.add(action);
            if (cancelled.get()) {
                close(action);
            }
        }

        void cancel() {
            cancelled.set(true);
            actions.forEach(TestCancellationToken::close);
        }

        private static void close(Closeable action) {
            try {
                action.close();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    private static HttpServer startServer(HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", handler);
        server.start();
        return server;
    }

    private static String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static TextProviderRequest request(String baseUrl, String apiKey) {
        return new TextProviderRequest(
                "tokenhub",
                baseUrl,
                apiKey,
                "hunyuan-text-test",
                List.of(new TextProviderMessage("user", "Hi")));
    }

    private static void writeEvent(OutputStream body, String event) throws IOException {
        body.write((event + "\n\n").getBytes(StandardCharsets.UTF_8));
        body.flush();
    }
}
