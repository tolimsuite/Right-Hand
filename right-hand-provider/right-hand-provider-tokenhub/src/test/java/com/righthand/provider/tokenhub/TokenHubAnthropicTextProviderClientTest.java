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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class TokenHubAnthropicTextProviderClientTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void exposesAnthropicProtocolAndNormalizesBaseUrls() {
        assertThat(TokenHubAnthropicTextProviderClient.PROTOCOL).isEqualTo("tokenhub-anthropic-messages");
        assertThat(new TokenHubAnthropicTextProviderClient().protocol()).isEqualTo("tokenhub-anthropic-messages");
        assertThat(TokenHubAnthropicTextProviderClient.messagesEndpoint("https://tokenhub.tencentmaas.com"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/messages");
        assertThat(TokenHubAnthropicTextProviderClient.messagesEndpoint("https://tokenhub.tencentmaas.com/v1"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/messages");
        assertThat(TokenHubAnthropicTextProviderClient.messagesEndpoint("https://tokenhub.tencentmaas.com/v1/"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/messages");
        assertThat(TokenHubAnthropicTextProviderClient.messagesEndpoint("https://tokenhub.tencentmaas.cn/"))
                .isEqualTo("https://tokenhub.tencentmaas.cn/v1/messages");
        assertThat(TokenHubAnthropicTextProviderClient.messagesEndpoint("https://tokenhub-intl.tencentmaas.com/v1/"))
                .isEqualTo("https://tokenhub-intl.tencentmaas.com/v1/messages");
        assertThat(TokenHubAnthropicTextProviderClient.messagesEndpoint("https://tokenhub-intl.tencentmaas.cn"))
                .isEqualTo("https://tokenhub-intl.tencentmaas.cn/v1/messages");

        TextProviderException exception = catchThrowableOfType(
                TextProviderException.class,
                () -> TokenHubAnthropicTextProviderClient.messagesEndpoint(" "));
        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_INVALID_REQUEST");
    }

    @Test
    void completesWithAnthropicHeadersSystemMessagesBlocksAndSummedUsage() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> xApiKey = new AtomicReference<>();
        AtomicReference<String> anthropicVersion = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            xApiKey.set(exchange.getRequestHeaders().getFirst("x-api-key"));
            anthropicVersion.set(exchange.getRequestHeaders().getFirst("anthropic-version"));
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, """
                    {
                      "id": "msg_1",
                      "type": "message",
                      "role": "assistant",
                      "content": [
                        {"type": "thinking", "thinking": "Let me think", "signature": "sig"},
                        {"type": "text", "text": "Hello "},
                        {"type": "text", "text": "world"},
                        {
                          "type": "tool_use",
                          "id": "toolu_1",
                          "name": "lookup",
                          "input": {"query": "x", "limit": 2}
                        }
                      ],
                      "stop_reason": "tool_use",
                      "usage": {
                        "input_tokens": 10,
                        "cache_read_input_tokens": 4,
                        "cache_creation_input_tokens": 2,
                        "output_tokens": 5
                      }
                    }
                    """);
        });
        try {
            TextProviderResult result = new TokenHubAnthropicTextProviderClient()
                    .complete(request(baseUrl(server), "anthropic-api-key"));

            assertThat(path.get()).isEqualTo("/v1/messages");
            assertThat(xApiKey.get()).isEqualTo("anthropic-api-key");
            assertThat(anthropicVersion.get()).isEqualTo("2023-06-01");
            assertThat(contentType.get()).startsWith("application/json");
            assertThat(authorization.get()).isNull();
            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("model").asString()).isEqualTo("hunyuan-anthropic-test");
            assertThat(body.get("max_tokens").asInt()).isEqualTo(4096);
            assertThat(body.get("system").asString()).isEqualTo("Rule one\nRule two");
            assertThat(body.get("stream").asBoolean()).isFalse();
            assertThat(body.get("messages").size()).isEqualTo(2);
            assertThat(body.get("messages").get(0).get("role").asString()).isEqualTo("user");
            assertThat(body.get("messages").get(0).get("content").asString()).isEqualTo("Hi");
            assertThat(body.get("messages").get(1).get("role").asString()).isEqualTo("assistant");
            assertThat(body.get("messages").get(1).get("content").asString()).isEqualTo("Hello");

            assertThat(result.content()).isEqualTo("Hello world");
            assertThat(result.reasoningContent()).isEqualTo("Let me think");
            assertThat(result.toolCalls()).hasSize(1);
            TextProviderToolCall toolCall = result.toolCalls().get(0);
            assertThat(toolCall.id()).isEqualTo("toolu_1");
            assertThat(toolCall.type()).isEqualTo("function");
            assertThat(toolCall.name()).isEqualTo("lookup");
            JsonNode arguments = OBJECT_MAPPER.readTree(toolCall.arguments());
            assertThat(arguments.get("query").asString()).isEqualTo("x");
            assertThat(arguments.get("limit").asInt()).isEqualTo(2);
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(16, 5, 21, 4, 0));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsToolUseWithoutTextAndSerializesMissingInputAsEmptyObject() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, """
                    {
                      "type": "message",
                      "content": [
                        {"type": "tool_use", "id": "toolu_2", "name": "ping", "input": {}}
                      ],
                      "usage": {"input_tokens": 3, "output_tokens": 1}
                    }
                    """);
        });
        try {
            TextProviderResult result = new TokenHubAnthropicTextProviderClient()
                    .complete(request(baseUrl(server), "anthropic-api-key"));

            assertThat(result.content()).isEmpty();
            assertThat(result.toolCalls()).hasSize(1);
            assertThat(result.toolCalls().get(0).arguments()).isEqualTo("{}");
            assertThat(result.usage()).isEqualTo(new TextProviderUsage(3, 1, 4, 0, 0));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsContentWithOnlyThinkingAndNoTextOrToolUse() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, """
                    {
                      "type": "message",
                      "content": [{"type": "thinking", "thinking": "only thinking"}],
                      "usage": {"input_tokens": 1, "output_tokens": 1}
                    }
                    """);
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
                            .complete(request(baseUrl(server), "anthropic-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
            assertThat(exception.getMessage()).isEqualTo("Text provider returned no content.");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsAnthropicHttpErrorWithoutCodeByStatusAndReqid() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 401, """
                    {"type":"error","error":{"type":"authentication_error","message":"Invalid API key super-secret-api-key","reqid":"req-anthropic-1"}}
                    """);
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
                            .complete(request(baseUrl(server), "super-secret-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_AUTH_FAILED");
            assertThat(exception.retryable()).isFalse();
            assertThat(exception.getMessage())
                    .contains("HTTP 401")
                    .contains("req-anthropic-1")
                    .contains("[REDACTED]")
                    .doesNotContain("super-secret-api-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsAnthropicRateLimitTypeAndRetryAfterHeader() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Retry-After", "9");
            respondJson(exchange, 429, """
                    {"type":"error","error":{"type":"rate_limit_error","message":"Slow down"}}
                    """);
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
                            .complete(request(baseUrl(server), "anthropic-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
            assertThat(exception.retryable()).isTrue();
            assertThat(exception.retryAfter()).isEqualTo(Duration.ofSeconds(9));
            assertThat(exception.getMessage()).contains("Retry-After: 9s").contains("Slow down");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsAnthropicErrorBodyReturnedWithSuccessfulHttpStatus() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, """
                    {"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}
                    """);
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubAnthropicTextProviderClient()
                            .complete(request(baseUrl(server), "anthropic-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
            assertThat(exception.retryable()).isTrue();
            assertThat(exception.getMessage()).contains("Overloaded");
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
                    () -> new TokenHubAnthropicTextProviderClient()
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
    void mapsOptionsMaxTokensToolsAndToolConversationIntoAnthropicBody() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, """
                    {"content":[{"type":"text","text":"ok"}]}
                    """);
        });
        try {
            TextProviderOptions options = new TextProviderOptions(
                    List.of(new TextProviderTool(
                            "lookup",
                            "Lookup a city",
                            Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string"))))),
                    "required",
                    null,
                    0.4,
                    0.7,
                    1024,
                    null,
                    null,
                    null,
                    null,
                    Map.of("metadata", Map.of("user_id", "u1"), "max_tokens", 1));
            TextProviderRequest request = new TextProviderRequest(
                    "tokenhub",
                    baseUrl(server),
                    "test-api-key",
                    "hunyuan-anthropic-test",
                    List.of(
                            new TextProviderMessage("system", "Be brief"),
                            new TextProviderMessage("user", "Hi"),
                            new TextProviderMessage(
                                    "assistant",
                                    "Need data",
                                    List.of(
                                            new TextProviderToolCall(
                                                    "toolu_1", "function", "lookup", "{\"city\":\"Beijing\"}"),
                                            new TextProviderToolCall(
                                                    "toolu_2", "function", "ping", "{}")),
                                    null,
                                    null),
                            new TextProviderMessage("tool", "{\"temp\":20}", List.of(), "toolu_1", "lookup"),
                            new TextProviderMessage("tool", "{}", List.of(), "toolu_2", "ping")),
                    options);

            new TokenHubAnthropicTextProviderClient().complete(request);

            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("max_tokens").asInt()).isEqualTo(1024);
            assertThat(body.get("temperature").asDouble()).isEqualTo(0.4);
            assertThat(body.get("top_p").asDouble()).isEqualTo(0.7);
            assertThat(body.get("metadata").get("user_id").asString()).isEqualTo("u1");

            JsonNode tool = body.get("tools").get(0);
            assertThat(tool.get("name").asString()).isEqualTo("lookup");
            assertThat(tool.get("description").asString()).isEqualTo("Lookup a city");
            assertThat(tool.get("input_schema").get("type").asString()).isEqualTo("object");
            assertThat(tool.has("function")).isFalse();
            assertThat(body.get("tool_choice").get("type").asString()).isEqualTo("any");

            JsonNode messages = body.get("messages");
            assertThat(messages.size()).isEqualTo(3);
            assertThat(messages.get(0).get("role").asString()).isEqualTo("user");
            assertThat(messages.get(0).get("content").asString()).isEqualTo("Hi");
            JsonNode assistant = messages.get(1);
            assertThat(assistant.get("role").asString()).isEqualTo("assistant");
            assertThat(assistant.get("content").isArray()).isTrue();
            assertThat(assistant.get("content").size()).isEqualTo(3);
            assertThat(assistant.get("content").get(0).get("type").asString()).isEqualTo("text");
            assertThat(assistant.get("content").get(0).get("text").asString()).isEqualTo("Need data");
            JsonNode firstToolUse = assistant.get("content").get(1);
            assertThat(firstToolUse.get("type").asString()).isEqualTo("tool_use");
            assertThat(firstToolUse.get("id").asString()).isEqualTo("toolu_1");
            assertThat(firstToolUse.get("name").asString()).isEqualTo("lookup");
            assertThat(firstToolUse.get("input").get("city").asString()).isEqualTo("Beijing");
            assertThat(assistant.get("content").get(2).get("id").asString()).isEqualTo("toolu_2");
            assertThat(assistant.get("content").get(2).get("input").isObject()).isTrue();

            JsonNode toolResult = messages.get(2);
            assertThat(toolResult.get("role").asString()).isEqualTo("user");
            assertThat(toolResult.get("content").isArray()).isTrue();
            assertThat(toolResult.get("content").size()).isEqualTo(2);
            assertThat(toolResult.get("content").get(0).get("type").asString()).isEqualTo("tool_result");
            assertThat(toolResult.get("content").get(0).get("tool_use_id").asString()).isEqualTo("toolu_1");
            assertThat(toolResult.get("content").get(0).get("content").asString()).isEqualTo("{\"temp\":20}");
            assertThat(toolResult.get("content").get(1).get("tool_use_id").asString()).isEqualTo("toolu_2");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void emitsToolUseWithoutTextContentAndDisablesParallelToolUseWhenRequested() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, "{\"content\":[{\"type\":\"text\",\"text\":\"ok\"}]}");
        });
        try {
            TextProviderOptions options = new TextProviderOptions(
                    List.of(), null, false, null, null, null, null, null, null, null, Map.of());
            TextProviderRequest request = new TextProviderRequest(
                    "tokenhub",
                    baseUrl(server),
                    "test-api-key",
                    "hunyuan-anthropic-test",
                    List.of(new TextProviderMessage(
                            "assistant",
                            null,
                            List.of(new TextProviderToolCall("toolu_1", "function", "lookup", "{}")),
                            null,
                            null)),
                    options);
            new TokenHubAnthropicTextProviderClient().complete(request);

            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("max_tokens").asInt()).isEqualTo(4096);
            assertThat(body.get("tool_choice").get("type").asString()).isEqualTo("auto");
            assertThat(body.get("tool_choice").get("disable_parallel_tool_use").asBoolean()).isTrue();
            JsonNode content = body.get("messages").get(0).get("content");
            assertThat(content.size()).isEqualTo(1);
            assertThat(content.get(0).get("type").asString()).isEqualTo("tool_use");
            assertThat(content.get(0).get("input").isObject()).isTrue();
        } finally {
            server.stop(0);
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
                List.of(
                        new TextProviderMessage("system", "Rule one"),
                        new TextProviderMessage("user", "Hi"),
                        new TextProviderMessage("system", "Rule two"),
                        new TextProviderMessage("assistant", "Hello")));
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
