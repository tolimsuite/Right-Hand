package cn.tolim.righthand.request.config;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ServiceConfigurationRestClientTest {

    @Test
    void readsResponsesThatArriveBeforeTheReadTimeout() throws IOException {
        HttpServer server = server();
        try {
            RestClient client = ServiceConfiguration.restClient(Duration.ofSeconds(2), Duration.ofSeconds(2));

            String body = client.get().uri(baseUrl(server) + "/fast").retrieve().body(String.class);

            assertEquals("ok", body);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void abortsARequestThatExceedsTheReadTimeout() throws IOException {
        CountDownLatch release = new CountDownLatch(1);
        HttpServer server = server(release);
        try {
            RestClient client = ServiceConfiguration.restClient(Duration.ofSeconds(2), Duration.ofMillis(200));

            assertThrows(ResourceAccessException.class,
                    () -> client.get().uri(baseUrl(server) + "/slow").retrieve().body(String.class));
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    private static HttpServer server() throws IOException {
        return server(new CountDownLatch(0));
    }

    private static HttpServer server(CountDownLatch release) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/fast", exchange -> {
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.createContext("/slow", exchange -> {
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        server.start();
        return server;
    }

    private static String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }
}
