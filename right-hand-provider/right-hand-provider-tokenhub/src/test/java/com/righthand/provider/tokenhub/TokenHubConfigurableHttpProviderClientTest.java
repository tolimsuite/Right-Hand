package com.righthand.provider.tokenhub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import com.righthand.provider.core.media.MediaProviderException;
import com.righthand.provider.core.media.MediaProviderRequest;
import com.righthand.provider.core.media.MediaProviderResult;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TokenHubConfigurableHttpProviderClientTest {
    private static final String IMAGE_DEFINITION = """
            {
              "operations": {
                "generate": {
                  "path": "/v1/images/generations",
                  "body": {"model": "${model}", "prompt": "${prompt}", "size": "${size:1024x1024}",
                           "refs": {"$each": "referenceImages", "$as": "url",
                                    "$template": {"type": "input_image", "image_url": "${url}"}}},
                  "task": {"resultUrlPaths": ["data[].url"]}
                },
                "edit": {
                  "path": "/v1/images/edits",
                  "body": {"model": "${model}", "prompt": "${prompt}",
                           "images": {"$each": "referenceImages", "$as": "url", "$template": "${url}"}},
                  "task": {"resultUrlPaths": ["data[].url"]}
                }
              }
            }
            """;

    private static final String ASYNC_DEFINITION = """
            {
              "operations": {
                "generate": {
                  "path": "/v1/videos/generations",
                  "body": {"model": "${model}", "prompt": "${prompt}", "duration": "${parameters.duration:5}"},
                  "task": {
                    "idPath": "data.task_id", "queryPath": "/v1/videos/tasks/{taskId}",
                    "statusPath": "data.status", "successStatuses": ["succeeded"],
                    "failureStatuses": ["failed"], "resultUrlPaths": ["data.result_url"],
                    "errorCodePaths": ["error.code"], "errorMessagePaths": ["error.message"]
                  }
                }
              },
              "metadataPaths": {"requestId": "request_id", "usage": "usage"}
            }
            """;

    private static TokenHubConfigurableHttpProviderClient client() {
        return new TokenHubConfigurableHttpProviderClient(1_000, 3_000, 5, 5_000);
    }

    @Test
    void rendersTemplateWithDefaultsAndReferenceImagesForImageGeneration() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = server(exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, "{\"data\":[{\"url\":\"https://cdn.example/out.png\"}]}");
        }, "/v1/images/generations");
        try {
            ImageProviderResult result = client().generate(new ImageProviderRequest(
                    "tokenhub", baseUrl(server), "key", "image-model", "a cat", null,
                    List.of("https://img/a.png"), "generate", Map.of(), IMAGE_DEFINITION));
            assertThat(result.imageUrl()).isEqualTo("https://cdn.example/out.png");
            assertThat(body.get()).contains("\"model\":\"image-model\"")
                    .contains("\"size\":\"1024x1024\"")
                    .contains("\"type\":\"input_image\"")
                    .contains("https://img/a.png");
        } finally { server.stop(0); }
    }

    @Test
    void selectsEditOperationAndUsesPerModelDefinition() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = server(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, "{\"data\":[{\"url\":\"https://cdn.example/edited.png\"}]}");
        }, "/v1/images/edits");
        try {
            ImageProviderResult result = client().generate(new ImageProviderRequest(
                    "tokenhub", baseUrl(server), "key", "image-model", "edit it", "512x512",
                    List.of("https://img/a.png"), "edit", Map.of(), IMAGE_DEFINITION));
            assertThat(result.imageUrl()).isEqualTo("https://cdn.example/edited.png");
            assertThat(path.get()).isEqualTo("/v1/images/edits");
            assertThat(body.get()).contains("\"images\":[\"https://img/a.png\"]");
        } finally { server.stop(0); }
    }

    @Test
    void pollsUntilSuccessUsingConfiguredQueryPathAndStatuses() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/v1/videos/generations")) {
                respond(exchange, 200, "{\"request_id\":\"req-1\",\"data\":{\"task_id\":\"t-9\"}}");
            } else if (path.equals("/v1/videos/tasks/t-9")) {
                if (calls.get() < 3) {
                    respond(exchange, 200, "{\"data\":{\"status\":\"running\"}}");
                } else {
                    respond(exchange, 200, "{\"data\":{\"status\":\"succeeded\",\"result_url\":\"https://cdn.example/v.mp4\"},\"usage\":{\"total_tokens\":9}}");
                }
            } else {
                respond(exchange, 404, "{}");
            }
        });
        server.start();
        try {
            MediaProviderResult result = client().generate(new MediaProviderRequest(
                    "tokenhub", baseUrl(server), "key", "video-model", "VIDEO", "a clip", "16:9",
                    List.of(), List.of(), List.of(), Map.of("duration", 8), ASYNC_DEFINITION));
            assertThat(result.url()).isEqualTo("https://cdn.example/v.mp4");
            assertThat(result.metadata()).containsEntry("taskId", "t-9").containsEntry("requestId", "req-1");
            assertThat(result.metadata()).containsKey("usage");
            assertThat(calls.get()).isEqualTo(3);
        } finally { server.stop(0); }
    }

    @Test
    void reportsTaskFailureWithErrorCodeAndDoesNotRetry() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            String path = exchange.getRequestURI().getPath();
            if (path.endsWith("/generations")) {
                respond(exchange, 200, "{\"data\":{\"task_id\":\"t-bad\"}}");
            } else {
                respond(exchange, 200, "{\"data\":{\"status\":\"failed\"},\"error\":{\"code\":\"content_policy\",\"message\":\"blocked\"}}");
            }
        });
        server.start();
        try {
            assertThatThrownBy(() -> client().generate(new MediaProviderRequest(
                    "tokenhub", baseUrl(server), "key", "video-model", "VIDEO", "x", null,
                    List.of(), List.of(), List.of(), Map.of(), ASYNC_DEFINITION)))
                    .isInstanceOf(MediaProviderException.class)
                    .satisfies(error -> {
                        MediaProviderException failure = (MediaProviderException) error;
                        assertThat(failure.code()).isEqualTo("TOKENHUB_MEDIA_TASK_FAILED");
                        assertThat(failure.retryable()).isFalse();
                        assertThat(failure.getMessage()).contains("content_policy").contains("blocked");
                    });
            assertThat(calls.get()).isEqualTo(2);
        } finally { server.stop(0); }
    }

    @Test
    void preservesRetryAfterOnHttpRateLimit() throws Exception {
        HttpServer server = server(exchange -> {
            exchange.getResponseHeaders().add("Retry-After", "12");
            respond(exchange, 429, "{\"error\":{\"code\":429001,\"message\":\"rate limited\"}}");
        }, "/v1/images/generations");
        try {
            assertThatThrownBy(() -> client().generate(new ImageProviderRequest(
                    "tokenhub", baseUrl(server), "key", "image-model", "a cat", null,
                    List.of(), "generate", Map.of(), IMAGE_DEFINITION)))
                    .isInstanceOf(ImageProviderException.class)
                    .satisfies(error -> {
                        ImageProviderException failure = (ImageProviderException) error;
                        assertThat(failure.retryable()).isTrue();
                        assertThat(failure.retryAfter()).isEqualTo(Duration.ofSeconds(12));
                        assertThat(failure.getMessage()).contains("Retry-After: 12s");
                    });
        } finally { server.stop(0); }
    }

    @Test
    void rejectsMissingDefinition() {
        assertThatThrownBy(() -> client().generate(new ImageProviderRequest(
                "tokenhub", "http://127.0.0.1:1", "key", "image-model", "a cat", null)))
                .isInstanceOf(ImageProviderException.class)
                .satisfies(error -> assertThat(((ImageProviderException) error).code())
                        .isEqualTo("TOKENHUB_INVALID_REQUEST"));
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle(com.sun.net.httpserver.HttpExchange exchange) throws Exception;
    }

    private static HttpServer server(ExchangeHandler handler, String path) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, exchange -> {
            try {
                handler.handle(exchange);
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
        server.start();
        return server;
    }

    private static String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) { output.write(bytes); }
    }
}