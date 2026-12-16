package com.righthand.provider.tokenhub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderOptions;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.provider.core.text.TextProviderTool;
import com.righthand.provider.core.text.TextProviderToolCall;
import com.righthand.provider.core.text.TextProviderUsage;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class TokenHubResponsesTextProviderClientTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void exposesResponsesProtocolAndNormalizesBaseUrls() {
        assertThat(TokenHubResponsesTextProviderClient.PROTOCOL).isEqualTo("tokenhub-responses");
        assertThat(new TokenHubResponsesTextProviderClient().protocol()).isEqualTo("tokenhub-responses");
        assertThat(TokenHubResponsesTextProviderClient.responsesEndpoint("https://tokenhub.tencentmaas.com"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/responses");
        assertThat(TokenHubResponsesTextProviderClient.responsesEndpoint("https://tokenhub.tencentmaas.com/v1"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/responses");
        assertThat(TokenHubResponsesTextProviderClient.responsesEndpoint("https://tokenhub.tencentmaas.com/v1/"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/responses");
        assertThat(TokenHubResponsesTextProviderClient.responsesEndpoint("https://tokenhub.tencentmaas.cn/"))
                .isEqualTo("https://tokenhub.tencentmaas.cn/v1/responses");
        assertThat(TokenHubResponsesTextProviderClient.responsesEndpoint("https://tokenhub-intl.tencentmaas.com/v1/"))
                .isEqualTo("https://tokenhub-intl.tencentmaas.com/v1/responses");
        assertThat(TokenHubResponsesTextProviderClient.responsesEndpoint("https://tokenhub-intl.tencentmaas.cn"))
                .isEqualTo("https://tokenhub-intl.tencentmaas.cn/v1/responses");
    }

    @Test
    void completesWithTextReasoningToolCallsUsageAndMappedInstructions() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, """
                    {
                      "id": "resp_1",
                      "object": "response",
                      "status": "completed",
                      "output": [
                        {
                          "type": "reasoning",
                          "summary": [
                            {"type": "summary_text", "text": "Because "},
                            {"type": "summary_text", "text": "it is true"}
                          ]
                        },
                        {
                          "type": "message",
                          "role": "assistant",
                          "content": [
                            {"type": "output_text", "text": "Hello "},
                            {"type": "output_text", "text": "world"}
                          ]
                        },
                        {
                          "type": "function_call",
                          "id": "fc_1",
                          "call_id": "call_1",
                          "name": "get_weather",
                          "arguments": "city=Beijing"
                        }
                      ],
                      "usage": {
                        "input_tokens": 11,
                        "output_tokens": 7,
                        "total_tokens": 18,
                        "input_tokens_details": {"cached_tokens": 3},
                        "output_tokens_details": {"reasoning_tokens": 5}
                      }
                    }
                    """);
        });
        try {
            TextProviderResult result = new TokenHubResponsesTextProviderClient()
                    .complete(request(baseUrl(server), "test-api-key"));

            assertThat(path.get()).isEqualTo("/v1/responses");
            assertThat(authorization.get()).isEqualTo("Bearer test-api-key");
            assertThat(contentType.get()).startsWith("application/json");
            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("model").asString()).isEqualTo("hunyuan-responses-test");
            assertThat(body.get("stream").asBoolean()).isFalse();
            assertThat(body.get("instructions").asString()).isEqualTo("Be concise\nUse Chinese");
            JsonNode input = body.get("input");
            assertThat(input.isArray()).isTrue();
            assertThat(input.size()).isEqualTo(2);
            assertThat(input.get(0).get("type").asString()).isEqualTo("message");
            assertThat(input.get(0).get("role").asString()).isEqualTo("user");
            assertThat(input.get(0).get("content").asString()).isEqualTo("Hi");
            assertThat(input.get(1).get("role").asString()).isEqualTo("assistant");
            assertThat(input.get(1).get("content").asString()).isEqualTo("Earlier");

            assertThat(result.content()).isEqualTo("Hello world");
            assertThat(result.reasoningContent()).isEqualTo("Because it is true");
            assertThat(result.toolCalls()).hasSize(1);
            TextProviderToolCall toolCall = result.toolCalls().get(0);
            assertThat(toolCall.id()).isEqualTo("call_1");
            assertThat(toolCall.type()).isEqualTo("function");
            assertThat(toolCall.name()).isEqualTo("get_weather");
            assertThat(toolCall.arguments()).isEqualTo("city=Beijing");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(11, 7, 18, 3, 5));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsToolCallsWithoutContentAndFallsBackToTheItemId() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, """
                    {
                      "status": "completed",
                      "output": [
                        {"type": "function_call", "id": "fc_fallback", "name": "lookup", "arguments": "city=Beijing"}
                      ]
                    }
                    """);
        });
        try {
            TextProviderResult result = new TokenHubResponsesTextProviderClient()
                    .complete(request(baseUrl(server), "test-api-key"));

            assertThat(result.content()).isEmpty();
            assertThat(result.toolCalls()).hasSize(1);
            assertThat(result.toolCalls().get(0).id()).isEqualTo("fc_fallback");
            assertThat(result.toolCalls().get(0).name()).isEqualTo("lookup");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsCompletedResponseWithOnlyReasoningAndNoContentOrToolCalls() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, """
                    {
                      "status": "completed",
                      "output": [
                        {"type": "reasoning", "summary": [{"type": "summary_text", "text": "only thinking"}]}
                      ]
                    }
                    """);
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubResponsesTextProviderClient()
                            .complete(request(baseUrl(server), "test-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
            assertThat(exception.getMessage()).isEqualTo("Text provider returned no content.");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsHttpErrorsThroughTokenHubMapperWithRetryAfterAndRedactedKey() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Retry-After", "17");
            respondJson(exchange, 429,
                    "{\"error\":{\"code\":\"429001\",\"message\":\"Too many requests for super-secret-api-key\",\"request_id\":\"req-rate-1\"}}");
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubResponsesTextProviderClient()
                            .complete(request(baseUrl(server), "super-secret-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
            assertThat(exception.retryable()).isTrue();
            assertThat(exception.retryAfter()).isEqualTo(Duration.ofSeconds(17));
            assertThat(exception.getMessage())
                    .contains("HTTP 429")
                    .contains("code 429001")
                    .contains("request_id req-rate-1")
                    .contains("[REDACTED]")
                    .contains("Retry-After: 17s")
                    .doesNotContain("super-secret-api-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsFailedStatusErrorAndTopLevelErrorFields() throws Exception {
        AtomicReference<String> responseBody = new AtomicReference<>("""
                {"status":"failed","error":{"code":"503001","message":"upstream down","request_id":"req-fail-1"}}
                """);
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, responseBody.get());
        });
        try {
            TextProviderException failed = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubResponsesTextProviderClient()
                            .complete(request(baseUrl(server), "test-api-key")));
            assertThat(failed).isNotNull();
            assertThat(failed.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
            assertThat(failed.retryable()).isTrue();

            responseBody.set("{\"error\":{\"code\":\"401002\",\"message\":\"bad key\",\"request_id\":\"req-key-1\"}}");
            TextProviderException errorField = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubResponsesTextProviderClient()
                            .complete(request(baseUrl(server), "test-api-key")));
            assertThat(errorField).isNotNull();
            assertThat(errorField.code()).isEqualTo("TOKENHUB_AUTH_FAILED");
            assertThat(errorField.retryable()).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsMalformedResponseWithoutLeakingTheBody() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, "not-json-secret");
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubResponsesTextProviderClient()
                            .complete(request(baseUrl(server), "super-secret-api-key")));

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
    void mapsNetworkFailureToRetryableUpstreamUnavailable() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        TextProviderException exception = catchThrowableOfType(
                TextProviderException.class,
                () -> new TokenHubResponsesTextProviderClient()
                        .complete(request("http://127.0.0.1:" + port, "super-secret-api-key")));

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage()).doesNotContain("super-secret-api-key");
    }

    @Test
    void mapsOptionsAndFunctionCallConversationIntoResponsesBody() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"ok\"}]}]}");
        });
        try {
            TextProviderOptions options = new TextProviderOptions(
                    List.of(new TextProviderTool(
                            "lookup",
                            "Lookup a city",
                            Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string"))))),
                    "auto",
                    false,
                    0.3,
                    0.8,
                    256,
                    null,
                    null,
                    null,
                    "high",
                    Map.of("store", false, "parallel_tool_calls", true, "max_output_tokens", 1));
            TextProviderRequest request = new TextProviderRequest(
                    "tokenhub",
                    baseUrl(server),
                    "test-api-key",
                    "hunyuan-responses-test",
                    List.of(
                            new TextProviderMessage("system", "Be brief"),
                            new TextProviderMessage("user", "Hi"),
                            new TextProviderMessage(
                                    "assistant",
                                    "Calling lookup",
                                    List.of(new TextProviderToolCall(
                                            "call_1", "function", "lookup", "{\"city\":\"Beijing\"}")),
                                    null,
                                    null),
                            new TextProviderMessage("tool", "{\"temp\":20}", List.of(), "call_1", "lookup")),
                    options);

            new TokenHubResponsesTextProviderClient().complete(request);

            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("instructions").asString()).isEqualTo("Be brief");
            assertThat(body.get("tool_choice").asString()).isEqualTo("auto");
            assertThat(body.get("parallel_tool_calls").asBoolean()).isFalse();
            assertThat(body.get("temperature").asDouble()).isEqualTo(0.3);
            assertThat(body.get("top_p").asDouble()).isEqualTo(0.8);
            assertThat(body.get("max_output_tokens").asInt()).isEqualTo(256);
            assertThat(body.get("reasoning").get("effort").asString()).isEqualTo("high");
            assertThat(body.get("store").asBoolean()).isFalse();

            JsonNode tool = body.get("tools").get(0);
            assertThat(tool.get("type").asString()).isEqualTo("function");
            assertThat(tool.get("name").asString()).isEqualTo("lookup");
            assertThat(tool.get("description").asString()).isEqualTo("Lookup a city");
            assertThat(tool.get("parameters").get("type").asString()).isEqualTo("object");
            assertThat(tool.has("function")).isFalse();

            JsonNode input = body.get("input");
            assertThat(input.size()).isEqualTo(4);
            assertThat(input.get(0).get("type").asString()).isEqualTo("message");
            assertThat(input.get(0).get("role").asString()).isEqualTo("user");
            assertThat(input.get(0).get("content").asString()).isEqualTo("Hi");
            assertThat(input.get(1).get("type").asString()).isEqualTo("message");
            assertThat(input.get(1).get("role").asString()).isEqualTo("assistant");
            assertThat(input.get(1).get("content").asString()).isEqualTo("Calling lookup");
            JsonNode functionCall = input.get(2);
            assertThat(functionCall.get("type").asString()).isEqualTo("function_call");
            assertThat(functionCall.get("call_id").asString()).isEqualTo("call_1");
            assertThat(functionCall.get("name").asString()).isEqualTo("lookup");
            assertThat(functionCall.get("arguments").asString()).isEqualTo("{\"city\":\"Beijing\"}");
            JsonNode functionOutput = input.get(3);
            assertThat(functionOutput.get("type").asString()).isEqualTo("function_call_output");
            assertThat(functionOutput.get("call_id").asString()).isEqualTo("call_1");
            assertThat(functionOutput.get("output").asString()).isEqualTo("{\"temp\":20}");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void omitsEmptyAssistantMessageWhenToolCallsHaveNoText() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"ok\"}]}]}");
        });
        try {
            TextProviderRequest request = new TextProviderRequest(
                    "tokenhub",
                    baseUrl(server),
                    "test-api-key",
                    "hunyuan-responses-test",
                    List.of(new TextProviderMessage(
                            "assistant",
                            null,
                            List.of(new TextProviderToolCall("call_1", "function", "lookup", "{}")),
                            null,
                            null)));
            new TokenHubResponsesTextProviderClient().complete(request);

            JsonNode input = OBJECT_MAPPER.readTree(requestBody.get()).get("input");
            assertThat(input.size()).isEqualTo(1);
            assertThat(input.get(0).get("type").asString()).isEqualTo("function_call");
            assertThat(input.get(0).get("call_id").asString()).isEqualTo("call_1");
        } finally {
            server.stop(0);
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
                List.of(
                        new TextProviderMessage("system", "Be concise"),
                        new TextProviderMessage("user", "Hi"),
                        new TextProviderMessage("system", "Use Chinese"),
                        new TextProviderMessage("assistant", "Earlier")));
    }

    private static void respondJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        try (OutputStream responseBody = exchange.getResponseBody()) {
            responseBody.write(response);
        }
    }
}
