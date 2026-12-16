package com.righthand.provider.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OpenAiCompatibleTextProviderClientTest {
    @Test
    void callsChatCompletionsAndMapsFirstChoiceContent() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = ("""
                    {"id":"chatcmpl-test","object":"chat.completion","choices":[{"index":0,"message":{"role":"assistant","content":"Hello from test"},"finish_reason":"stop"}],"usage":{"total_tokens":7}}
                    """).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            OpenAiCompatibleTextProviderClient client = new OpenAiCompatibleTextProviderClient();
            TextProviderResult result = client.complete(new TextProviderRequest(
                    "openai",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/",
                    "test-api-key",
                    "gpt-text-test",
                    List.of(new TextProviderMessage("user", "Hi"))));

            assertThat(result.content()).isEqualTo("Hello from test");
            assertThat(authorization.get()).isEqualTo("Bearer test-api-key");
            assertThat(requestBody.get())
                    .contains("\"model\":\"gpt-text-test\"")
                    .contains("\"stream\":false")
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
            byte[] response = "{\"error\":\"secret-response-body\"}"
                    .getBytes(StandardCharsets.UTF_8);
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

            assertThatThrownBy(() -> client.complete(request))
                    .isInstanceOfSatisfying(TextProviderException.class, exception -> {
                        assertThat(exception.code()).isEqualTo("PROVIDER_REQUEST_FAILED");
                        assertThat(exception.getMessage()).isEqualTo("Text provider request failed (HTTP 500).");
                        assertThat(exception.getMessage())
                                .doesNotContain("secret-response-body")
                                .doesNotContain("super-secret-api-key");
                    });
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsResponseWithoutChoicesContent() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            byte[] response = "{\"choices\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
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
                    "test-api-key",
                    "gpt-text-test",
                    List.of(new TextProviderMessage("user", "Hi")));

            assertThatThrownBy(() -> client.complete(request))
                    .isInstanceOfSatisfying(TextProviderException.class, exception -> {
                        assertThat(exception.code()).isEqualTo("PROVIDER_EMPTY_RESULT");
                        assertThat(exception.getMessage()).isEqualTo("Text provider returned no content.");
                    });
        } finally {
            server.stop(0);
        }
    }
}
