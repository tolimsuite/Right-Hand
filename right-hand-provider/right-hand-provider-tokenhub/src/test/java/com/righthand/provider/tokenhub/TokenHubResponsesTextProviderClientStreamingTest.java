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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class TokenHubResponsesTextProviderClientStreamingTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void streamsTextReasoningAndUsageFromNamedEvents() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> accept = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            accept.set(exchange.getRequestHeaders().getFirst("Accept"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        event: response.created
                        data: {"type":"response.created","response":{"id":"resp_1","status":"in_progress"}}
                        """);
                writeEvent(body, """
                        event: response.output_text.delta
                        data: {"type":"response.output_text.delta","output_index":0,"content_index":0,"delta":"Hello "}
                        """);
                writeEvent(body, """
                        event: response.reasoning_summary_text.delta
                        data: {"type":"response.reasoning_summary_text.delta","output_index":1,"summary_index":0,"delta":"think "}
                        """);
                writeEvent(body, """
                        event: response.output_text.delta
                        data: {"type":"response.output_text.delta","output_index":0,"content_index":0,"delta":"world"}
                        """);
                writeEvent(body, """
                        event: response.reasoning_summary_text.delta
                        data: {"type":"response.reasoning_summary_text.delta","output_index":1,"summary_index":0,"delta":"more"}
                        """);
                writeEvent(body, """
                        event: response.completed
                        data: {"type":"response.completed","response":{"status":"completed","output":[{"type":"message","content":[{"type":"output_text","text":"Hello world"}]},{"type":"reasoning","summary":[{"type":"summary_text","text":"think more"}]}],"usage":{"input_tokens":9,"output_tokens":4,"total_tokens":13,"input_tokens_details":{"cached_tokens":2},"output_tokens_details":{"reasoning_tokens":3}}}}
                        """);
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            List<String> reasoningDeltas = new CopyOnWriteArrayList<>();
            List<TextProviderUsage> usages = new CopyOnWriteArrayList<>();
            DeltaListener listener = listener(deltas, reasoningDeltas, usages);

            TextProviderResult result = new TokenHubResponsesTextProviderClient()
                    .stream(request(baseUrl(server), "test-api-key"), listener);

            assertThat(path.get()).isEqualTo("/v1/responses");
            assertThat(authorization.get()).isEqualTo("Bearer test-api-key");
            assertThat(accept.get()).contains("text/event-stream");
            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("model").asString()).isEqualTo("hunyuan-responses-test");
            assertThat(body.get("stream").asBoolean()).isTrue();
            assertThat(deltas).containsExactly("Hello ", "world");
            assertThat(reasoningDeltas).containsExactly("think ", "more");
            assertThat(usages).containsExactly(new TextProviderUsage(9, 4, 13, 2, 3));
            assertThat(result.content()).isEqualTo("Hello world");
            assertThat(result.reasoningContent()).isEqualTo("think more");
            assertThat(result.toolCalls()).isEmpty();
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(9, 4, 13, 2, 3));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void streamsFunctionCallDeltasAndBuildsFinalToolCall() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        event: response.output_item.added
                        data: {"type":"response.output_item.added","output_index":1,"item":{"id":"fc_1","type":"function_call","call_id":"call_1","name":"lookup","arguments":""}}
                        """);
                writeEvent(body, """
                        event: response.function_call_arguments.delta
                        data: {"type":"response.function_call_arguments.delta","output_index":1,"item_id":"fc_1","delta":"city="}
                        """);
                writeEvent(body, """
                        event: response.function_call_arguments.delta
                        data: {"type":"response.function_call_arguments.delta","output_index":1,"item_id":"fc_1","delta":"Beijing"}
                        """);
                writeEvent(body, """
                        event: response.output_item.done
                        data: {"type":"response.output_item.done","output_index":1,"item":{"id":"fc_1","type":"function_call","call_id":"call_1","name":"lookup","arguments":"city=Beijing"}}
                        """);
                writeEvent(body, """
                        event: response.completed
                        data: {"type":"response.completed","response":{"status":"completed","output":[{"type":"function_call","id":"fc_1","call_id":"call_1","name":"lookup","arguments":"city=Beijing"}],"usage":{"input_tokens":5,"output_tokens":8,"total_tokens":13}}}
                        """);
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            List<TextProviderToolCallDelta> toolCallDeltas = new CopyOnWriteArrayList<>();
            List<TextProviderUsage> usages = new CopyOnWriteArrayList<>();
            DeltaListener listener = new DeltaListener() {
                @Override
                public void onDelta(String delta) {
                    deltas.add(delta);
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

            TextProviderResult result = new TokenHubResponsesTextProviderClient()
                    .stream(request(baseUrl(server), "test-api-key"), listener);

            assertThat(deltas).isEmpty();
            assertThat(toolCallDeltas).hasSize(3);
            assertThat(toolCallDeltas.get(0).index()).isEqualTo(1);
            assertThat(toolCallDeltas.get(0).id()).isEqualTo("call_1");
            assertThat(toolCallDeltas.get(0).type()).isEqualTo("function");
            assertThat(toolCallDeltas.get(0).name()).isEqualTo("lookup");
            assertThat(toolCallDeltas.get(0).argumentsDelta()).isEmpty();
            assertThat(toolCallDeltas.get(1).index()).isEqualTo(1);
            assertThat(toolCallDeltas.get(1).argumentsDelta()).isEqualTo("city=");
            assertThat(toolCallDeltas.get(2).argumentsDelta()).isEqualTo("Beijing");
            assertThat(toolCallDeltas.stream()
                            .map(TextProviderToolCallDelta::argumentsDelta)
                            .reduce("", String::concat))
                    .isEqualTo("city=Beijing");
            assertThat(usages).containsExactly(new TextProviderUsage(5, 8, 13, 0, 0));
            assertThat(result.content()).isEmpty();
            assertThat(result.toolCalls()).hasSize(1);
            TextProviderToolCall toolCall = result.toolCalls().get(0);
            assertThat(toolCall.id()).isEqualTo("call_1");
            assertThat(toolCall.type()).isEqualTo("function");
            assertThat(toolCall.name()).isEqualTo("lookup");
            assertThat(toolCall.arguments()).isEqualTo("city=Beijing");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(5, 8, 13, 0, 0));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsDataOnlySseAndDoneMarkerWithoutCompletedEvent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"type\":\"response.output_text.delta\",\"delta\":\"Hi\"}");
                writeEvent(body, "data: {\"type\":\"response.output_text.delta\",\"delta\":\" there\"}");
                writeEvent(body, "data: [DONE]");
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderResult result = new TokenHubResponsesTextProviderClient()
                    .stream(request(baseUrl(server), "test-api-key"), deltas::add);

            assertThat(deltas).containsExactly("Hi", " there");
            assertThat(result.content()).isEqualTo("Hi there");
            assertThat(result.usage()).isNull();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsErrorEventAfterSuccessfulHttpStatus() throws Exception {
        TextProviderException exception = streamFailure("""
                event: response.output_text.delta
                data: {"type":"response.output_text.delta","delta":"partial"}

                event: error
                data: {"type":"error","code":"429001","message":"Too many requests","request_id":"req-stream-1"}

                data: [DONE]
                """);

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage())
                .contains("code 429001")
                .contains("request_id req-stream-1")
                .contains("Too many requests")
                .doesNotContain("test-api-key");
    }

    @Test
    void mapsResponseFailedEventError() throws Exception {
        TextProviderException exception = streamFailure("""
                event: response.failed
                data: {"type":"response.failed","response":{"status":"failed","error":{"code":"503001","message":"upstream down","request_id":"req-failed-1"}}}
                """);

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage()).contains("upstream down").contains("req-failed-1");
    }

    @Test
    void rejectsStreamEndingWithoutTerminalEvent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"type\":\"response.output_text.delta\",\"delta\":\"partial-secret-text\"}");
            }
        });
        try {
            List<String> deltas = new CopyOnWriteArrayList<>();
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubResponsesTextProviderClient()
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
        TextProviderException exception = streamFailure("""
                data: not-json-secret

                data: [DONE]
                """);

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("PROVIDER_INVALID_RESPONSE");
        assertThat(exception.getMessage())
                .isEqualTo("TokenHub returned an invalid response.")
                .doesNotContain("not-json-secret")
                .doesNotContain("test-api-key");
    }

    @Test
    void reportsEmptyResultWhenOnlyReasoningWasStreamed() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        data: {"type":"response.reasoning_summary_text.delta","delta":"only thinking"}
                        """);
                writeEvent(body, "data: [DONE]");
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
                    () -> new TokenHubResponsesTextProviderClient()
                            .stream(request(baseUrl(server), "test-api-key"), listener));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
            assertThat(exception.getMessage()).isEqualTo("Text provider returned no content.");
            assertThat(reasoningDeltas).containsExactly("only thinking");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void callsUsageOnlyOnceFromCompletedResponse() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        data: {"type":"response.output_text.delta","delta":"Hi"}
                        """);
                writeEvent(body, """
                        data: {"type":"response.completed","response":{"status":"completed","output":[],"usage":{"input_tokens":2,"output_tokens":1,"total_tokens":3}}}
                        """);
            }
        });
        try {
            List<TextProviderUsage> usages = new CopyOnWriteArrayList<>();
            new TokenHubResponsesTextProviderClient().stream(
                    request(baseUrl(server), "test-api-key"),
                    new DeltaListener() {
                        @Override
                        public void onDelta(String delta) {
                        }

                        @Override
                        public void onUsage(TextProviderUsage usage) {
                            usages.add(usage);
                        }
                    });
            assertThat(usages).containsExactly(new TextProviderUsage(2, 1, 3));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void buildsToolCallsFromCompletedOutputWithoutPriorEvents() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, """
                        event: response.completed
                        data: {"type":"response.completed","response":{"status":"completed","output":[{"type":"function_call","id":"fc_3","call_id":"call_3","name":"lookup","arguments":"city=Beijing"}],"usage":{"input_tokens":3,"output_tokens":2,"total_tokens":5}}}
                        """);
            }
        });
        try {
            List<TextProviderToolCallDelta> toolCallDeltas = new CopyOnWriteArrayList<>();
            TextProviderResult result = new TokenHubResponsesTextProviderClient().stream(
                    request(baseUrl(server), "test-api-key"),
                    new DeltaListener() {
                        @Override
                        public void onDelta(String delta) {
                        }

                        @Override
                        public void onToolCallDelta(TextProviderToolCallDelta delta) {
                            toolCallDeltas.add(delta);
                        }
                    });

            assertThat(toolCallDeltas).hasSize(1);
            assertThat(toolCallDeltas.get(0).id()).isEqualTo("call_3");
            assertThat(toolCallDeltas.get(0).name()).isEqualTo("lookup");
            assertThat(toolCallDeltas.get(0).argumentsDelta()).isEqualTo("city=Beijing");
            assertThat(result.toolCalls()).hasSize(1);
            assertThat(result.toolCalls().get(0).id()).isEqualTo("call_3");
            assertThat(result.toolCalls().get(0).arguments()).isEqualTo("city=Beijing");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(3, 2, 5));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsHttpFailureBeforeStreaming() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] response = "{\"error\":{\"message\":\"Invalid API key\",\"code\":\"401002\",\"request_id\":\"req-auth-1\"}}"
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
                    () -> new TokenHubResponsesTextProviderClient()
                            .stream(request(baseUrl(server), "super-secret-api-key"), delta -> { }));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_AUTH_FAILED");
            assertThat(exception.retryable()).isFalse();
            assertThat(exception.getMessage())
                    .contains("HTTP 401")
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
                writeEvent(body, "data: {\"type\":\"response.output_text.delta\",\"delta\":\"Hel\"}");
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
                    () -> new TokenHubResponsesTextProviderClient()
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

    private static DeltaListener listener(
            List<String> deltas, List<String> reasoningDeltas, List<TextProviderUsage> usages) {
        return new DeltaListener() {
            @Override
            public void onDelta(String delta) {
                deltas.add(delta);
            }

            @Override
            public void onReasoningDelta(String delta) {
                reasoningDeltas.add(delta);
            }

            @Override
            public void onUsage(TextProviderUsage usage) {
                usages.add(usage);
            }
        };
    }

    private static TextProviderException streamFailure(String sseBody) throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(sseBody.getBytes(StandardCharsets.UTF_8));
                body.flush();
            }
        });
        try {
            return catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubResponsesTextProviderClient()
                            .stream(request(baseUrl(server), "test-api-key"), delta -> { }));
        } finally {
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
        server.createContext("/v1/responses", handler);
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
                "hunyuan-responses-test",
                List.of(new TextProviderMessage("user", "Hi")));
    }

    private static void writeEvent(OutputStream body, String event) throws IOException {
        body.write((event.stripTrailing() + "\n\n").getBytes(StandardCharsets.UTF_8));
        body.flush();
    }
}
