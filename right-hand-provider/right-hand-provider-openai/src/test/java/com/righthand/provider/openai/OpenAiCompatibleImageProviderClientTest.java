package com.righthand.provider.openai;

import static org.assertj.core.api.Assertions.assertThat;

import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OpenAiCompatibleImageProviderClientTest {
    @Test
    void callsImagesGenerationsAndMapsResultUrl() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/images/generations", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"data\":[{\"url\":\"https://cdn.example.test/out.png\"}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            OpenAiCompatibleImageProviderClient client = new OpenAiCompatibleImageProviderClient();
            ImageProviderResult result = client.generate(new ImageProviderRequest(
                    "openai",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                    "test-api-key",
                    "gpt-image-test",
                    "A lighthouse",
                    "1024x1024"));

            assertThat(result.imageUrl()).isEqualTo("https://cdn.example.test/out.png");
            assertThat(authorization.get()).isEqualTo("Bearer test-api-key");
            assertThat(requestBody.get())
                    .contains("\"model\":\"gpt-image-test\"")
                    .contains("\"prompt\":\"A lighthouse\"")
                    .contains("\"size\":\"1024x1024\"");
        } finally {
            server.stop(0);
        }
    }
}
