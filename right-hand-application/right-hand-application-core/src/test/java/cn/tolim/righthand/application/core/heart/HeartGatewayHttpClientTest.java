package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HeartGatewayHttpClientTest {
    private HttpServer server;
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> tenant = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void readsRegistryAndSendsServiceHeaders() throws IOException {
        server.createContext("/api/v1/models/registry", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            tenant.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            respond(exchange, 200, """
                    {
                      "version": "v1",
                      "source": "config",
                      "degraded": false,
                      "degraded_reason": null,
                      "routing_enabled": true,
                      "strategy": "quality",
                      "models": [
                        {
                          "route_key": "volcengine:doubao-seedance-2-5-260628",
                          "provider": "seedance",
                          "vendor": "volcengine",
                          "harness_product": "seedance.video",
                          "model_name": "doubao-seedance-2-5-260628",
                          "status": "active",
                          "priority": 90,
                          "region": "cn-beijing",
                          "version": "v1",
                          "modality": "video",
                          "task": "video_generation",
                          "availability": "on_demand",
                          "capabilities": {
                            "max_duration_ms": 15000,
                            "min_duration_ms": 4000,
                            "resolutions": ["480p", "768p"],
                            "aspect_ratios": ["16:9", "9:16"],
                            "supports_audio": true,
                            "supports_reference_image": false,
                            "supports_first_last_frame": true,
                            "dimensions": [2560, 1024],
                            "context_length": 32000
                          },
                          "relay_ready": true
                        }
                      ]
                    }
                    """);
        });

        HeartGatewayHttpClient client = client();
        HeartRouteCatalog catalog = client.fetchRouteCatalog();

        assertEquals("Bearer test-token", authorization.get());
        assertEquals("right-hand", tenant.get());
        assertTrue(catalog.isRoutingEnabled());
        assertEquals(1, catalog.getCount());
        assertEquals(
                "volcengine:doubao-seedance-2-5-260628",
                catalog.getModels().get(0).getRouteKey());
        assertEquals("doubao-seedance-2-5-260628", catalog.getModels().get(0).getModelName());
        assertEquals("volcengine", catalog.getModels().get(0).getVendor());
        assertEquals("seedance.video", catalog.getModels().get(0).getHarnessProduct());
        assertTrue(catalog.getModels().get(0).isRelayReady());
        HeartRouteView route = catalog.getModels().get(0);
        assertEquals("480p", route.getCapabilities().path("resolutions").get(0).asText());
        assertEquals("video", route.getModality());
        assertEquals("video_generation", route.getTask());
        assertEquals("on_demand", route.getAvailability());
        assertEquals(15L, route.getMaxDurationSeconds());
        assertEquals(4L, route.getMinDurationSeconds());
        assertEquals(List.of("480p", "768p"), route.getResolutions());
        assertEquals(List.of("16:9", "9:16"), route.getAspectRatios());
        assertEquals(List.of(2560, 1024), route.getDimensions());
        assertEquals(32000, route.getContextLength());
        assertEquals(Boolean.TRUE, route.getSupportsAudio());
        assertEquals(Boolean.FALSE, route.getSupportsReferenceImage());
        assertEquals(Boolean.TRUE, route.getSupportsFirstLastFrame());
    }

    @Test
    void translatesUpstreamFailureIntoServiceException() throws IOException {
        server.createContext(
                "/api/v1/models/registry",
                exchange ->
                        respond(exchange, 503, "{\"error\":{\"code\":\"provider_unavailable\",\"message\":\"down\"}}"));
        ServiceException failure = assertThrows(ServiceException.class, () -> client().fetchRouteCatalog());
        assertEquals(502, failure.getCode());
    }

    private HeartGatewayHttpClient client() {
        HeartGatewayProperties properties = new HeartGatewayProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setServiceToken("test-token");
        properties.setTenantId("right-hand");
        return new HeartGatewayHttpClient(properties, new ObjectMapper());
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
