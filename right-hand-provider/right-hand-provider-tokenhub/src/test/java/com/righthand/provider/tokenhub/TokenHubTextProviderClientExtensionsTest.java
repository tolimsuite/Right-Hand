package com.righthand.provider.tokenhub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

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
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

class TokenHubTextProviderClientExtensionsTest {

    @Test
    void completesWithReasoningContentToolCallsAndUsageDetailsWhenContentIsEmpty() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, """
                    {
                      "choices": [{
                        "index": 0,
                        "message": {
                          "role": "assistant",
                          "content": "",
                          "reasoning_content": "Let me reason",
                          "tool_calls": [
                            {"id": "call_1", "type": "function", "function": {"name": "lookup", "arguments": "query=x"}},
                            {"id": "call_2", "type": "function", "function": {"name": "ping", "arguments": "{}"}}
                          ]
                        }
                      }],
                      "usage": {
                        "prompt_tokens": 10,
                        "completion_tokens": 4,
                        "total_tokens": 14,
                        "prompt_tokens_details": {"cached_tokens": 2},
                        "completion_tokens_details": {"reasoning_tokens": 1}
                      }
                    }
                    """);
        });
        try {
            TextProviderResult result = new TokenHubTextProviderClient("")
                    .complete(request(baseUrl(server), "tokenhub-api-key"));

            assertThat(result.content()).isEmpty();
            assertThat(result.reasoningContent()).isEqualTo("Let me reason");
            assertThat(result.toolCalls()).hasSize(2);
            TextProviderToolCall first = result.toolCalls().get(0);
            assertThat(first.id()).isEqualTo("call_1");
            assertThat(first.type()).isEqualTo("function");
            assertThat(first.name()).isEqualTo("lookup");
            assertThat(first.arguments()).isEqualTo("query=x");
            assertThat(result.toolCalls().get(1).id()).isEqualTo("call_2");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(10, 4, 14, 2, 1));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void streamsReasoningToolCallDeltasAndUsageAndBuildsFinalToolCalls() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"think \"}}]}");
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"more\"}}]}");
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"content\":\"Answer \"}}]}");
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"look\",\"arguments\":\"city=\"}}]}}]}");
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"Beijing\"}}]}}]}");
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":1,\"id\":\"call_2\",\"type\":\"function\",\"function\":{\"name\":\"ping\",\"arguments\":\"{}\"}}]}}]}");
                writeEvent(body, "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":11,\"completion_tokens\":5,\"total_tokens\":16,\"prompt_tokens_details\":{\"cached_tokens\":3},\"completion_tokens_details\":{\"reasoning_tokens\":2}}}");
                writeEvent(body, "data: [DONE]");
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

            TextProviderResult result = new TokenHubTextProviderClient("")
                    .stream(request(baseUrl(server), "tokenhub-api-key"), listener);

            assertThat(deltas).containsExactly("Answer ");
            assertThat(reasoningDeltas).containsExactly("think ", "more");
            assertThat(toolCallDeltas).hasSize(3);
            assertThat(toolCallDeltas.get(0).index()).isEqualTo(0);
            assertThat(toolCallDeltas.get(0).id()).isEqualTo("call_1");
            assertThat(toolCallDeltas.get(0).type()).isEqualTo("function");
            assertThat(toolCallDeltas.get(0).name()).isEqualTo("look");
            assertThat(toolCallDeltas.get(0).argumentsDelta()).isEqualTo("city=");
            assertThat(toolCallDeltas.get(1).argumentsDelta()).isEqualTo("Beijing");
            assertThat(toolCallDeltas.get(1).id()).isNull();
            assertThat(toolCallDeltas.get(2).index()).isEqualTo(1);
            assertThat(toolCallDeltas.get(2).id()).isEqualTo("call_2");
            assertThat(toolCallDeltas.get(2).name()).isEqualTo("ping");
            assertThat(usages).containsExactly(new TextProviderUsage(11, 5, 16, 3, 2));

            assertThat(result.content()).isEqualTo("Answer ");
            assertThat(result.reasoningContent()).isEqualTo("think more");
            assertThat(result.toolCalls()).hasSize(2);
            assertThat(result.toolCalls().get(0).id()).isEqualTo("call_1");
            assertThat(result.toolCalls().get(0).type()).isEqualTo("function");
            assertThat(result.toolCalls().get(0).name()).isEqualTo("look");
            assertThat(result.toolCalls().get(0).arguments()).isEqualTo("city=Beijing");
            assertThat(result.toolCalls().get(1).id()).isEqualTo("call_2");
            assertThat(result.toolCalls().get(1).name()).isEqualTo("ping");
            assertThat(result.toolCalls().get(1).arguments()).isEqualTo("{}");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(11, 5, 16, 3, 2));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsStreamedToolCallsWithoutContent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeEvent(body, "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_9\",\"type\":\"function\",\"function\":{\"name\":\"lookup\",\"arguments\":\"{}\"}}]}}]}");
                writeEvent(body, "data: [DONE]");
            }
        });
        try {
            TextProviderResult result = new TokenHubTextProviderClient("")
                    .stream(request(baseUrl(server), "tokenhub-api-key"), delta -> { });

            assertThat(result.content()).isEmpty();
            assertThat(result.toolCalls()).hasSize(1);
            assertThat(result.toolCalls().get(0).id()).isEqualTo("call_9");
            assertThat(result.toolCalls().get(0).arguments()).isEqualTo("{}");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void completeStillRejectsReasoningOnlyResponse() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, """
                    {"choices":[{"message":{"role":"assistant","content":"","reasoning_content":"only thinking"}}]}
                    """);
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("")
                            .complete(request(baseUrl(server), "tokenhub-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
        } finally {
            server.stop(0);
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

    private static void respondJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        try (OutputStream responseBody = exchange.getResponseBody()) {
            responseBody.write(response);
        }
    }

    private static void writeEvent(OutputStream body, String event) throws IOException {
        body.write((event + "\n\n").getBytes(StandardCharsets.UTF_8));
        body.flush();
    }
}
