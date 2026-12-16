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
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class TokenHubTextProviderClientTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void exposesTokenHubChatProtocol() {
        assertThat(TokenHubTextProviderClient.PROTOCOL).isEqualTo("tokenhub-chat");
        assertThat(new TokenHubTextProviderClient("").protocol()).isEqualTo("tokenhub-chat");
    }

    @Test
    void completesAgainstNormalizedV1EndpointAndMapsFirstChoiceContent() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> waitTimeout = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            waitTimeout.set(exchange.getRequestHeaders().getFirst("X-Tokenhub-Wait-Timeout"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200,
                    "{\"id\":\"chatcmpl-test\",\"object\":\"chat.completion\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"Hello from TokenHub\"},\"finish_reason\":\"stop\"}],\"usage\":{\"total_tokens\":7}}");
        });
        try {
            TextProviderResult result = new TokenHubTextProviderClient("")
                    .complete(request(baseUrl(server), "test-api-key"));

            assertThat(result.content()).isEqualTo("Hello from TokenHub");
            assertThat(path.get()).isEqualTo("/v1/chat/completions");
            assertThat(authorization.get()).isEqualTo("Bearer test-api-key");
            assertThat(waitTimeout.get()).isNull();
            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("model").asString()).isEqualTo("hunyuan-text-test");
            assertThat(body.get("stream").asBoolean()).isFalse();
            assertThat(body.size()).isEqualTo(3);
            assertThat(body.get("messages").size()).isEqualTo(1);
            assertThat(body.get("messages").get(0).get("role").asString()).isEqualTo("user");
            assertThat(body.get("messages").get(0).get("content").asString()).isEqualTo("Hi");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void normalizesSupportedBaseUrlVariantsToV1ChatCompletions() {
        assertThat(TokenHubTextProviderClient.chatCompletionsEndpoint("https://tokenhub.tencentmaas.com"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/chat/completions");
        assertThat(TokenHubTextProviderClient.chatCompletionsEndpoint("https://tokenhub.tencentmaas.com/v1"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/chat/completions");
        assertThat(TokenHubTextProviderClient.chatCompletionsEndpoint("https://tokenhub.tencentmaas.com/v1/"))
                .isEqualTo("https://tokenhub.tencentmaas.com/v1/chat/completions");
        assertThat(TokenHubTextProviderClient.chatCompletionsEndpoint("https://tokenhub.tencentmaas.cn/"))
                .isEqualTo("https://tokenhub.tencentmaas.cn/v1/chat/completions");
        assertThat(TokenHubTextProviderClient.chatCompletionsEndpoint("https://tokenhub-intl.tencentmaas.com/v1/"))
                .isEqualTo("https://tokenhub-intl.tencentmaas.com/v1/chat/completions");
        assertThat(TokenHubTextProviderClient.chatCompletionsEndpoint("https://tokenhub-intl.tencentmaas.cn"))
                .isEqualTo("https://tokenhub-intl.tencentmaas.cn/v1/chat/completions");
    }

    @Test
    void sendsConfiguredWaitTimeoutHeader() throws Exception {
        AtomicReference<String> waitTimeout = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            waitTimeout.set(exchange.getRequestHeaders().getFirst("X-Tokenhub-Wait-Timeout"));
            respondJson(exchange, 200, successResponse("Hello from TokenHub"));
        });
        try {
            new TokenHubTextProviderClient("120s").complete(request(baseUrl(server), "test-api-key"));
            assertThat(waitTimeout.get()).isEqualTo("120s");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void omitsAuthorizationHeaderWhenApiKeyIsBlank() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>("present");
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respondJson(exchange, 200, successResponse("Hello from TokenHub"));
        });
        try {
            TextProviderResult result = new TokenHubTextProviderClient("")
                    .complete(request(baseUrl(server), ""));
            assertThat(result.content()).isEqualTo("Hello from TokenHub");
            assertThat(authorization.get()).isNull();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsTextContentPartsInMessageContent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200,
                    "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":[{\"type\":\"text\",\"text\":\"Hello \"},{\"type\":\"text\",\"text\":\"from parts\"}]}}]}");
        });
        try {
            TextProviderResult result = new TokenHubTextProviderClient("")
                    .complete(request(baseUrl(server), "test-api-key"));
            assertThat(result.content()).isEqualTo("Hello from parts");
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @MethodSource("httpErrorCases")
    void mapsHttpErrorResponsesToStableCodes(HttpErrorCase errorCase) throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] response = errorCase.responseBody().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (errorCase.retryAfter() != null) {
                exchange.getResponseHeaders().add("Retry-After", errorCase.retryAfter());
            }
            exchange.sendResponseHeaders(errorCase.status(), response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("").complete(request(baseUrl(server), "super-secret-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo(errorCase.expectedCode());
            assertThat(exception.retryable()).isEqualTo(errorCase.expectedRetryable());
            assertThat(exception.getMessage())
                    .contains("HTTP " + errorCase.status())
                    .contains("code " + errorCase.code())
                    .contains("request_id " + errorCase.requestId())
                    .contains(errorCase.errorMessage())
                    .doesNotContain("super-secret-api-key")
                    .doesNotContain("raw-secret-body");
            if (errorCase.retryAfter() != null) {
                assertThat(exception.getMessage()).contains("Retry-After: " + errorCase.retryAfter() + "s");
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    void doesNotLeakOpaqueErrorBody() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().add("Retry-After", "4");
            respondJson(exchange, 502, "<html>super-secret-response-body</html>");
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("").complete(request(baseUrl(server), "super-secret-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
            assertThat(exception.retryable()).isTrue();
            assertThat(exception.getMessage())
                    .doesNotContain("super-secret-response-body")
                    .doesNotContain("super-secret-api-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void redactsApiKeyEchoedInUpstreamErrorMessage() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 401,
                    "{\"error\":{\"message\":\"Invalid API key super-secret-api-key\",\"code\":\"401002\",\"request_id\":\"req-auth-1\"}}");
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("").complete(request(baseUrl(server), "super-secret-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("TOKENHUB_AUTH_FAILED");
            assertThat(exception.getMessage())
                    .contains("[REDACTED]")
                    .doesNotContain("super-secret-api-key");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsResponseWithoutContent() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"\"}}]}");
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("").complete(request(baseUrl(server), "test-api-key")));

            assertThat(exception).isNotNull();
            assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
            assertThat(exception.getMessage()).isEqualTo("Text provider returned no content.");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsMalformedJsonResponseWithoutLeakingBody() throws Exception {
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            respondJson(exchange, 200, "not-json-secret");
        });
        try {
            TextProviderException exception = catchThrowableOfType(
                    TextProviderException.class,
                    () -> new TokenHubTextProviderClient("").complete(request(baseUrl(server), "super-secret-api-key")));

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
                () -> new TokenHubTextProviderClient("")
                        .complete(request("http://127.0.0.1:" + port, "super-secret-api-key")));

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage()).doesNotContain("super-secret-api-key");
    }

    @Test
    void mapsOptionsExtraParametersAndToolMessagesIntoChatBody() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, successResponse("ok"));
        });
        try {
            TextProviderOptions options = new TextProviderOptions(
                    List.of(new TextProviderTool(
                            "lookup",
                            "Lookup a city",
                            Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string"))))),
                    "auto",
                    false,
                    0.2,
                    0.9,
                    128,
                    0.1,
                    0.2,
                    42L,
                    "high",
                    Map.of("top_k", 5, "temperature", 99.0, "model", "overridden", "stream", true));
            TextProviderRequest request = new TextProviderRequest(
                    "tokenhub",
                    baseUrl(server),
                    "test-api-key",
                    "hunyuan-text-test",
                    List.of(
                            new TextProviderMessage("system", "Be brief"),
                            new TextProviderMessage("user", "Hi"),
                            new TextProviderMessage(
                                    "assistant",
                                    "Call lookup",
                                    List.of(new TextProviderToolCall(
                                            "call_1", "function", "lookup", "{\"city\":\"Beijing\"}")),
                                    null,
                                    null),
                            new TextProviderMessage("tool", "{\"temp\":20}", List.of(), "call_1", "lookup")),
                    options);

            new TokenHubTextProviderClient("").complete(request);

            JsonNode body = OBJECT_MAPPER.readTree(requestBody.get());
            assertThat(body.get("model").asString()).isEqualTo("hunyuan-text-test");
            assertThat(body.get("stream").asBoolean()).isFalse();
            assertThat(body.get("top_k").asInt()).isEqualTo(5);
            assertThat(body.get("temperature").asDouble()).isEqualTo(0.2);

            JsonNode tool = body.get("tools").get(0);
            assertThat(tool.get("type").asString()).isEqualTo("function");
            assertThat(tool.get("function").get("name").asString()).isEqualTo("lookup");
            assertThat(tool.get("function").get("description").asString()).isEqualTo("Lookup a city");
            assertThat(tool.get("function").get("parameters").get("type").asString()).isEqualTo("object");
            assertThat(body.get("tool_choice").asString()).isEqualTo("auto");
            assertThat(body.get("parallel_tool_calls").asBoolean()).isFalse();
            assertThat(body.get("top_p").asDouble()).isEqualTo(0.9);
            assertThat(body.get("max_tokens").asInt()).isEqualTo(128);
            assertThat(body.get("presence_penalty").asDouble()).isEqualTo(0.1);
            assertThat(body.get("frequency_penalty").asDouble()).isEqualTo(0.2);
            assertThat(body.get("seed").asLong()).isEqualTo(42L);
            assertThat(body.get("reasoning_effort").asString()).isEqualTo("high");

            JsonNode messages = body.get("messages");
            assertThat(messages.size()).isEqualTo(4);
            JsonNode assistant = messages.get(2);
            assertThat(assistant.get("role").asString()).isEqualTo("assistant");
            assertThat(assistant.get("content").asString()).isEqualTo("Call lookup");
            assertThat(assistant.get("tool_calls").get(0).get("id").asString()).isEqualTo("call_1");
            assertThat(assistant.get("tool_calls").get(0).get("type").asString()).isEqualTo("function");
            assertThat(assistant.get("tool_calls").get(0).get("function").get("name").asString())
                    .isEqualTo("lookup");
            assertThat(assistant.get("tool_calls").get(0).get("function").get("arguments").asString())
                    .isEqualTo("{\"city\":\"Beijing\"}");
            JsonNode toolMessage = messages.get(3);
            assertThat(toolMessage.get("role").asString()).isEqualTo("tool");
            assertThat(toolMessage.get("content").asString()).isEqualTo("{\"temp\":20}");
            assertThat(toolMessage.get("tool_call_id").asString()).isEqualTo("call_1");
            assertThat(toolMessage.get("name").asString()).isEqualTo("lookup");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void emitsNullChatContentForAssistantToolCallsWithoutText() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respondJson(exchange, 200, successResponse("ok"));
        });
        try {
            TextProviderRequest request = new TextProviderRequest(
                    "tokenhub",
                    baseUrl(server),
                    "test-api-key",
                    "hunyuan-text-test",
                    List.of(new TextProviderMessage(
                            "assistant",
                            null,
                            List.of(new TextProviderToolCall("call_1", "function", "lookup", "{}")),
                            null,
                            null)));
            new TokenHubTextProviderClient("").complete(request);

            JsonNode message = OBJECT_MAPPER.readTree(requestBody.get()).get("messages").get(0);
            assertThat(message.get("content").isNull()).isTrue();
            assertThat(message.get("tool_calls").get(0).get("id").asString()).isEqualTo("call_1");
        } finally {
            server.stop(0);
        }
    }

    private static Stream<HttpErrorCase> httpErrorCases() {
        return Stream.of(
                new HttpErrorCase(
                        401,
                        "{\"error\":{\"message\":\"Invalid API key\",\"code\":\"401002\",\"request_id\":\"req-auth-1\",\"ignored\":\"raw-secret-body\"}}",
                        null,
                        "TOKENHUB_AUTH_FAILED",
                        false,
                        "401002",
                        "req-auth-1",
                        "Invalid API key"),
                new HttpErrorCase(
                        403,
                        "{\"error\":{\"message\":\"Account arrears\",\"code\":\"403004\",\"request_id\":\"req-balance-1\",\"ignored\":\"raw-secret-body\"}}",
                        null,
                        "TOKENHUB_INSUFFICIENT_BALANCE",
                        false,
                        "403004",
                        "req-balance-1",
                        "Account arrears"),
                new HttpErrorCase(
                        400,
                        "{\"error\":{\"message\":\"Model not found\",\"code\":\"400004\",\"request_id\":\"req-model-1\",\"ignored\":\"raw-secret-body\"}}",
                        null,
                        "TOKENHUB_MODEL_NOT_FOUND",
                        false,
                        "400004",
                        "req-model-1",
                        "Model not found"),
                new HttpErrorCase(
                        429,
                        "{\"error\":{\"message\":\"Too many requests\",\"code\":429001,\"request_id\":\"req-rate-1\",\"ignored\":\"raw-secret-body\"}}",
                        "17",
                        "TOKENHUB_RATE_LIMITED",
                        true,
                        "429001",
                        "req-rate-1",
                        "Too many requests"),
                new HttpErrorCase(
                        503,
                        "{\"error\":{\"message\":\"Service temporarily unavailable\",\"code\":\"503001\",\"request_id\":\"req-upstream-1\",\"ignored\":\"raw-secret-body\"}}",
                        null,
                        "TOKENHUB_UPSTREAM_UNAVAILABLE",
                        true,
                        "503001",
                        "req-upstream-1",
                        "Service temporarily unavailable"));
    }

    private static String successResponse(String content) {
        return "{\"id\":\"chatcmpl-test\",\"object\":\"chat.completion\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\""
                + content + "\"},\"finish_reason\":\"stop\"}],\"usage\":{\"total_tokens\":7}}";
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

    private record HttpErrorCase(
            int status,
            String responseBody,
            String retryAfter,
            String expectedCode,
            boolean expectedRetryable,
            String code,
            String requestId,
            String errorMessage) {
    }
}
