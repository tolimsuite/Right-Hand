package com.righthand.provider.tokenhub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.righthand.provider.core.text.StreamCancellationToken;
import com.righthand.provider.core.text.StreamingTextProviderClient.DeltaListener;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.provider.core.text.TextProviderToolCall;
import com.righthand.provider.core.text.TextProviderToolCallDelta;
import com.righthand.provider.core.text.TextProviderUsage;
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
import org.junit.jupiter.api.Test;

class TokenHubAnthropicTextProviderClientStreamingTest {

    @Test
    void streamsTextThinkingToolUseUsageAndStopEvents() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        event: message_start
                        data: {"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","content":[],"usage":{"input_tokens":12,"cache_read_input_tokens":3,"cache_creation_input_tokens":2,"output_tokens":1}}}
                        """);
                writeEvent(body, """
                        event: content_block_start
                        data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hello "}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"world"}}
                        """);
                writeEvent(body, """
                        event: content_block_stop
                        data: {"type":"content_block_stop","index":0}
                        """);
                writeEvent(body, """
                        event: content_block_start
                        data: {"type":"content_block_start","index":1,"content_block":{"type":"thinking","thinking":""}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":1,"delta":{"type":"thinking_delta","thinking":"think "}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":1,"delta":{"type":"thinking_delta","thinking":"more"}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":1,"delta":{"type":"signature_delta","signature":"sig"}}
                        """);
                writeEvent(body, """
                        event: content_block_stop
                        data: {"type":"content_block_stop","index":1}
                        """);
                writeEvent(body, """
                        event: content_block_start
                        data: {"type":"content_block_start","index":2,"content_block":{"type":"tool_use","id":"toolu_1","name":"lookup","input":{}}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"first"}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"second"}}
                        """);
                writeEvent(body, """
                        event: content_block_stop
                        data: {"type":"content_block_stop","index":2}
                        """);
                writeEvent(body, """
                        event: ping
                        data: {"type":"ping"}
                        """);
                writeEvent(body, """
                        event: message_delta
                        data: {"type":"message_delta","delta":{"stop_reason":"tool_use"},"usage":{"output_tokens":7}}
                        """);
                writeEvent(body, """
                        event: message_stop
                        data: {"type":"message_stop"}
                        """);
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            List<String> reasoningDeltas = new CopyOnWriteArrayList<>();
            List<TextProviderToolCallDelta> toolCallDeltas = new CopyOnWriteArrayList<>();
            List<TextProviderUsage> usages = new CopyOnWriteArrayList<>();
            DeltaListener listener = new DeltaListener() {
                @Override
                public void onDelta(String delta) {
                    deltas.add(delta);
                }

                @Override
                public void onReasoningDelta(String delta) {
                    reasoningDeltas.add(delta);
                }

                @Override
                public void onToolCallDelta(TextProviderToolCallDelta delta) {
                    toolCallDeltas.add(delta);
                }

                @Override
                public void onUsage(TextProviderUsage usage) {
                    usages.add(usage);
                }
            };

            TextProviderResult result = new TokenHubAnthropicTextProviderClient()
                    .stream(request(baseUrl(server), "anthropic-api-key"), listener);

            assertThat(deltas).containsExactly("Hello ", "world");
            assertThat(reasoningDeltas).containsExactly("think ", "more");
            assertThat(toolCallDeltas).hasSize(3);
            assertThat(toolCallDeltas.get(0).index()).isEqualTo(2);
            assertThat(toolCallDeltas.get(0).id()).isEqualTo("toolu_1");
            assertThat(toolCallDeltas.get(0).type()).isEqualTo("function");
            assertThat(toolCallDeltas.get(0).name()).isEqualTo("lookup");
            assertThat(toolCallDeltas.get(0).argumentsDelta()).isEmpty();
            assertThat(toolCallDeltas.get(1).argumentsDelta()).isEqualTo("first");
            assertThat(toolCallDeltas.get(2).argumentsDelta()).isEqualTo("second");
            assertThat(usages).containsExactly(new TextProviderUsage(17, 7, 24, 3, 0));
            assertThat(result.content()).isEqualTo("Hello world");
            assertThat(result.reasoningContent()).isEqualTo("think more");
            assertThat(result.toolCalls()).hasSize(1);
            TextProviderToolCall toolCall = result.toolCalls().get(0);
            assertThat(toolCall.id()).isEqualTo("toolu_1");
            assertThat(toolCall.type()).isEqualTo("function");
            assertThat(toolCall.name()).isEqualTo("lookup");
            assertThat(toolCall.arguments()).isEqualTo("firstsecond");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(17, 7, 24, 3, 0));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsStreamedToolUseWithoutText() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        data: {"type":"message_start","message":{"id":"msg_2","usage":{"input_tokens":4,"output_tokens":0}}}
                        """);
                writeEvent(body, """
                        data: {"type":"content_block_start","index":0,"content_block":{"type":"tool_use","id":"toolu_2","name":"ping","input":{}}}
                        """);
                writeEvent(body, """
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"input_json_delta","partial_json":"{}"}}
                        """);
                writeEvent(body, """
                        data: {"type":"message_delta","usage":{"output_tokens":2}}
                        """);
                writeEvent(body, "data: {\"type\":\"message_stop\"}");
            }
        });
        try {
            TextProviderResult result = new TokenHubAnthropicTextProviderClient()
                    .stream(request(baseUrl(server), "anthropic-api-key"), delta -> { });

            assertThat(result.content()).isEmpty();
            assertThat(result.toolCalls()).hasSize(1);
            assertThat(result.toolCalls().get(0).id()).isEqualTo("toolu_2");
            assertThat(result.toolCalls().get(0).arguments()).isEqualTo("{}");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(4, 2, 6, 0, 0));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void streamsDataOnlyEventsAndReportsMessageStartUsageWhenNoMessageDeltaArrives() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        data: {"type":"message_start","message":{"id":"msg_3","usage":{"input_tokens":4,"cache_read_input_tokens":1,"output_tokens":2}}}
                        """);
                writeEvent(body, """
                        data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}
                        """);
                writeEvent(body, """
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hi"}}
                        """);
                writeEvent(body, "data: {\"type\":\"message_stop\"}");
            }
        });
        try {
            List<TextProviderUsage> usages = new CopyOnWriteArrayList<>();
            TextProviderResult result = new TokenHubAnthropicTextProviderClient().stream(
                    request(baseUrl(server), "anthropic-api-key"),
                    new DeltaListener() {
                        @Override
                        public void onDelta(String delta) {
                        }

                        @Override
                        public void onUsage(TextProviderUsage usage) {
                            usages.add(usage);
                        }
                    });

            assertThat(result.content()).isEqualTo("Hi");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(5, 2, 7, 1, 0));
            assertThat(usages).containsExactly(new TextProviderUsage(5, 2, 7, 1, 0));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsStreamErrorMessageEvent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        event: content_block_start
                        data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}
                        """);
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"partial"}}
                        """);
                writeEvent(body, """
                        event: error
                        data: {"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}
                        """);
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
                            .stream(request(baseUrl(server), "anthropic-api-key"), deltas::add));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
            assertThat(exception.retryable()).isTrue();
            assertThat(exception.getMessage()).contains("Overloaded");
            assertThat(deltas).containsExactly("partial");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsStreamEndingWithoutMessageStop() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        event: content_block_delta
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"partial-secret-text"}}
                        """);
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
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
    void reportsEmptyResultWhenOnlyThinkingWasStreamed() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        data: {"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":""}}
                        """);
                writeEvent(body, """
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"only thinking"}}
                        """);
                writeEvent(body, "data: {\"type\":\"message_stop\"}");
            }
        });
        try {
            List<String> reasoningDeltas = new CopyOnWriteArrayList<>();
            DeltaListener listener = new DeltaListener() {
                @Override
                public void onDelta(String delta) {
                }

                @Override
                public void onReasoningDelta(String delta) {
                    reasoningDeltas.add(delta);
                }
            };
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
                            .stream(request(baseUrl(server), "anthropic-api-key"), listener));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
            assertThat(reasoningDeltas).containsExactly("only thinking");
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
                    () -> new TokenHubAnthropicTextProviderClient()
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
    void mapsHttpFailureBeforeStreamingWithAnthropicHeaders() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] response = "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"Invalid API key super-secret-api-key\"}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(401, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
                            .stream(request(baseUrl(server), "super-secret-api-key"), delta -> { }));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_AUTH_FAILED");
            assertThat(exception.retryable()).isFalse();
            assertThat(exception.getMessage())
                    .contains("HTTP 401")
                    .contains("[REDACTED]")
                    .doesNotContain("super-secret-api-key");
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
                writeEvent(body, """
                        data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hel"}}
                        """);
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
                    () -> new TokenHubAnthropicTextProviderClient()
                            .stream(
                                    request(baseUrl(server), "anthropic-api-key"),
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
        server.createContext("/v1/messages", handler);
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
                "hunyuan-anthropic-test",
                List.of(new TextProviderMessage("user", "Hi")));
    }

    private static void writeEvent(OutputStream body, String event) throws IOException {
        body.write((event.stripTrailing() + "\n\n").getBytes(StandardCharsets.UTF_8));
        body.flush();
    }
}
