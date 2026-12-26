package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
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
                      "registry_version": "v1-abc123",
                      "updated_at": "2026-12-25T00:00:00Z",
                      "source": "config",
                      "degraded": false,
                      "degraded_reason": null,
                      "routing_enabled": true,
                      "strategy": "quality",
                      "models": [
                        {
                          "route_key": "tencent:minimax-video-h3-lite",
                          "provider": "tencent",
                          "vendor": "minimax",
                          "harness_product": "tokenhub.video",
                          "model_name": "minimax-video-h3-lite",
                          "status": "active",
                          "priority": 90,
                          "region": "cn-guangzhou",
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
        assertEquals("v1-abc123", catalog.getRegistryVersion());
        assertEquals("2026-12-25T00:00:00Z", catalog.getUpdatedAt());
        assertEquals("tencent:minimax-video-h3-lite", catalog.getModels().get(0).getRouteKey());
        assertEquals("minimax-video-h3-lite", catalog.getModels().get(0).getModelName());
        assertEquals("minimax", catalog.getModels().get(0).getVendor());
        assertEquals("tokenhub.video", catalog.getModels().get(0).getHarnessProduct());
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

    @Test
    void preservesProviderTimeoutAndJobFailureAsDistinctTaskErrors() throws IOException {
        AtomicReference<String> errorCode = new AtomicReference<>();
        server.createContext(
                "/api/v1/generation/tasks",
                exchange -> respond(
                        exchange, 502, "{\"error\":{\"code\":\"" + errorCode.get() + "\",\"message\":\"upstream\"}}"));
        errorCode.set("provider_timeout");
        ServiceException timeout = assertThrows(
                ServiceException.class, () -> client().createGenerationTask(Map.of("value", "test"), null));
        TaskErrorResult timeoutError = TaskErrorSnapshot.read(timeout.getTaskErrorJson());
        assertEquals(502, timeout.getCode());
        assertEquals(TaskErrorCode.UPSTREAM_TIMEOUT.name(), timeoutError.getErrorCode());
        assertEquals(TaskErrorCode.UPSTREAM_TIMEOUT.getUserMessage(), timeoutError.getUserMessage());

        errorCode.set("provider_job_failed");
        ServiceException failed = assertThrows(
                ServiceException.class, () -> client().createGenerationTask(Map.of("value", "test"), null));
        TaskErrorResult failedError = TaskErrorSnapshot.read(failed.getTaskErrorJson());
        assertEquals(TaskErrorCode.UPSTREAM_SERVER_ERROR.name(), failedError.getErrorCode());
        assertTrue(!TaskErrorCode.UPSTREAM_TIMEOUT.getUserMessage().equals(failedError.getUserMessage()));
    }

    private static String fullCatalog(String version, String updatedAt, String... routeModels) {
        String models = String.join(",", routeModels);
        return "{\"version\":\"" + version + "\",\"registry_version\":\"" + version
                + "\",\"updated_at\":\"" + updatedAt
                + "\",\"source\":\"config\",\"degraded\":false,\"degradation_reason\":null,"
                + "\"routing_enabled\":true,\"strategy\":\"quality\",\"count\":" + routeModels.length
                + ",\"models\":[" + models + "]}";
    }

    private static String model(String routeKey, String displayName, String status, int priority, boolean relayReady) {
        return "{\"route_key\":\"" + routeKey + "\",\"provider\":\"tencent\",\"vendor\":\"qwen\","
                + "\"model_name\":\"" + routeKey.substring(routeKey.indexOf(':') + 1) + "\","
                + "\"display_name\":\"" + displayName + "\",\"status\":\"" + status + "\","
                + "\"priority\":" + priority + ",\"modality\":\"text\",\"task\":\"chat\","
                + "\"capabilities\":{\"context_length\":32000,\"resolutions\":[\"720p\"]},"
                + "\"relay_ready\":" + relayReady + "}";
    }

    private static String deltaCatalog(
            String version, String updatedAt, String since, String upsertJson, String removedJson) {
        return "{\"version\":\"" + version + "\",\"registry_version\":\"" + version
                + "\",\"updated_at\":\"" + updatedAt + "\",\"source\":\"config+database\","
                + "\"degraded\":false,\"degradation_reason\":null,\"routing_enabled\":true,\"strategy\":\"quality\","
                + "\"since\":\"" + since + "\",\"mode\":\"incremental\",\"up_to_date\":"
                + (upsertJson.isEmpty() && removedJson.isEmpty() ? "true" : "false") + ","
                + "\"change_count\":" + (countItems(upsertJson) + countItems(removedJson)) + ","
                + "\"changes\":{\"upsert\":[" + upsertJson + "],\"removed\":[" + removedJson + "]}}";
    }

    private static int countItems(String jsonItems) {
        if (jsonItems == null || jsonItems.isBlank()) return 0;
        int count = 0;
        int depth = 0;
        boolean inString = false;
        boolean topLevelObject = false;
        for (int index = 0; index < jsonItems.length(); index++) {
            char ch = jsonItems.charAt(index);
            if (ch == '"') inString = !inString;
            if (inString) continue;
            if (ch == '{') {
                if (depth == 0) count++;
                depth++;
                topLevelObject = true;
            } else if (ch == '}') {
                depth--;
            }
        }
        if (!topLevelObject) {
            return jsonItems.isBlank() ? 0 : jsonItems.split(",").length;
        }
        return count;
    }

    @Test
    void followsIncrementalSinceAndMergesUpsertsAndRemovals() throws IOException {
        List<String> queries = new java.util.concurrent.CopyOnWriteArrayList<>();
        AtomicReference<String> deltaAuthorization = new AtomicReference<>();
        AtomicReference<String> deltaTenant = new AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/api/v1/models/registry", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            queries.add(query == null ? "" : query);
            int call = calls.incrementAndGet();
            if (call == 1) {
                respond(
                        exchange,
                        200,
                        fullCatalog(
                                "v1-aaa",
                                "2026-12-26T00:00:00Z",
                                model("tencent:a", "A", "active", 10, true),
                                model("tencent:b", "B", "active", 20, false)));
                return;
            }
            if (call == 2) {
                deltaAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                deltaTenant.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
                respond(
                        exchange,
                        200,
                        deltaCatalog(
                                "v1-bbb",
                                "2026-12-26T00:00:05Z",
                                "v1-aaa",
                                model("tencent:b", "B updated", "disabled", 7, false) + ","
                                        + model("tencent:c", "C", "active", 30, true),
                                "\"tencent:a\""));
                return;
            }
            respond(exchange, 200, deltaCatalog("v1-bbb", "2026-12-26T00:00:05Z", "v1-bbb", "", ""));
        });

        HeartGatewayHttpClient client = client();
        HeartRouteCatalog first = client.fetchRouteCatalog();
        assertEquals(List.of(""), queries);
        assertEquals("v1-aaa", first.getRegistryVersion());
        assertEquals(2, first.getCount());
        // Callers may rewrite the returned catalog (listRoutes filters models/count); the mirror must stay intact.
        first.setModels(new java.util.ArrayList<>());
        first.setCount(0);

        HeartRouteCatalog second = client.fetchRouteCatalog();
        assertEquals(List.of("", "since=v1-aaa"), queries);
        assertEquals("Bearer test-token", deltaAuthorization.get());
        assertEquals("right-hand", deltaTenant.get());
        assertEquals("v1-bbb", second.getVersion());
        assertEquals("v1-bbb", second.getRegistryVersion());
        assertEquals("2026-12-26T00:00:05Z", second.getUpdatedAt());
        assertEquals("config+database", second.getSource());
        assertTrue(second.isRoutingEnabled());
        assertEquals("quality", second.getStrategy());
        assertEquals(2, second.getCount());
        assertEquals(2, second.getModels().size());
        assertTrue(second.getModels().stream().noneMatch(view -> "tencent:a".equals(view.getRouteKey())));
        HeartRouteView updatedB = second.getModels().stream()
                .filter(view -> "tencent:b".equals(view.getRouteKey()))
                .findFirst()
                .orElseThrow();
        assertEquals("B updated", updatedB.getDisplayName());
        assertEquals("disabled", updatedB.getStatus());
        assertEquals(7, updatedB.getPriority());
        HeartRouteView addedC = second.getModels().stream()
                .filter(view -> "tencent:c".equals(view.getRouteKey()))
                .findFirst()
                .orElseThrow();
        assertEquals("C", addedC.getDisplayName());
        assertTrue(addedC.isRelayReady());
        assertEquals(32000, addedC.getContextLength());
        // The returned catalog is a copy: dropping a route from it must not modify the mirror.
        second.setModels(new java.util.ArrayList<>(List.of(addedC)));

        HeartRouteCatalog third = client.fetchRouteCatalog();
        assertEquals(List.of("", "since=v1-aaa", "since=v1-bbb"), queries);
        assertEquals(3, queries.size());
        assertEquals("v1-bbb", third.getRegistryVersion());
        assertEquals(2, third.getCount());
        assertTrue(third.getModels().stream().anyMatch(view -> "tencent:b".equals(view.getRouteKey())));
        assertTrue(third.getModels().stream().anyMatch(view -> "tencent:c".equals(view.getRouteKey())));
    }

    @Test
    void fallsBackToFullCatalogWhenSinceIsUnknown() throws IOException {
        List<String> queries = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.concurrent.atomic.AtomicInteger fullCalls = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/api/v1/models/registry", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            queries.add(query == null ? "" : query);
            if ("since=v1-old".equals(query)) {
                respond(
                        exchange,
                        410,
                        "{\"error\":{\"code\":\"since_unknown\",\"message\":\"registry version is not known; fetch the full registry\","
                                + "\"details\":{\"parameter\":\"since\",\"action\":\"fetch_full_registry\"}}}");
                return;
            }
            if ("since=v1-new".equals(query)) {
                respond(exchange, 200, deltaCatalog("v1-new", "2026-12-26T00:01:00Z", "v1-new", "", ""));
                return;
            }
            int full = fullCalls.incrementAndGet();
            if (full == 1) {
                respond(
                        exchange,
                        200,
                        fullCatalog("v1-old", "2026-12-26T00:00:00Z", model("tencent:a", "A old", "active", 10, true)));
                return;
            }
            respond(
                    exchange,
                    200,
                    fullCatalog(
                            "v1-new",
                            "2026-12-26T00:01:00Z",
                            model("tencent:a", "A new", "active", 11, true),
                            model("tencent:b", "B", "active", 12, true)));
        });

        HeartGatewayHttpClient client = client();
        HeartRouteCatalog first = client.fetchRouteCatalog();
        assertEquals("v1-old", first.getRegistryVersion());
        assertEquals(1, first.getCount());

        HeartRouteCatalog second = client.fetchRouteCatalog();
        assertEquals(List.of("", "since=v1-old", ""), queries);
        assertEquals("v1-new", second.getRegistryVersion());
        assertEquals("2026-12-26T00:01:00Z", second.getUpdatedAt());
        assertEquals(2, second.getCount());
        assertEquals("A new", second.getModels().get(0).getDisplayName());
        assertEquals(2, fullCalls.get());

        HeartRouteCatalog third = client.fetchRouteCatalog();
        assertEquals("since=v1-new", queries.get(3));
        assertEquals("v1-new", third.getRegistryVersion());
        assertEquals(2, third.getCount());
        assertEquals(2, fullCalls.get());
    }

    @Test
    void fallsBackToFullCatalogWhenHeartDoesNotSupportSince() throws IOException {
        List<String> queries = new java.util.concurrent.CopyOnWriteArrayList<>();
        server.createContext("/api/v1/models/registry", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            queries.add(query == null ? "" : query);
            if (query != null) {
                respond(
                        exchange,
                        501,
                        "{\"error\":{\"code\":\"since_not_supported\",\"message\":\"incremental registry sync via since is not implemented\"}}");
                return;
            }
            respond(
                    exchange,
                    200,
                    fullCatalog("v1-legacy", "2026-12-26T00:02:00Z", model("tencent:a", "A", "active", 10, true)));
        });

        HeartGatewayHttpClient client = client();
        HeartRouteCatalog catalog = client.fetchRouteCatalog();
        assertEquals("v1-legacy", catalog.getRegistryVersion());
        assertEquals(1, catalog.getCount());
        assertEquals(List.of(""), queries);

        HeartRouteCatalog second = client.fetchRouteCatalog();
        assertEquals(List.of("", "since=v1-legacy", ""), queries);
        assertEquals("v1-legacy", second.getRegistryVersion());
        assertEquals(1, second.getCount());
        assertEquals("tencent:a", second.getModels().get(0).getRouteKey());

        client.fetchRouteCatalog();
        assertEquals(5, queries.size());
        assertEquals("since=v1-legacy", queries.get(3));
        assertEquals("", queries.get(4));
    }

    @Test
    void propagatesNonResyncDeltaErrorsAndKeepsMirror() throws IOException {
        List<String> queries = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/api/v1/models/registry", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            queries.add(query == null ? "" : query);
            int call = calls.incrementAndGet();
            if (call == 1) {
                respond(
                        exchange,
                        200,
                        fullCatalog("v1-old", "2026-12-26T00:03:00Z", model("tencent:a", "A", "active", 10, true)));
                return;
            }
            if (call == 2) {
                respond(exchange, 503, "{\"error\":{\"code\":\"provider_unavailable\",\"message\":\"down\"}}");
                return;
            }
            respond(exchange, 200, deltaCatalog("v1-old", "2026-12-26T00:03:00Z", "v1-old", "", ""));
        });

        HeartGatewayHttpClient client = client();
        assertEquals(1, client.fetchRouteCatalog().getCount());
        ServiceException failure = assertThrows(ServiceException.class, client::fetchRouteCatalog);
        assertEquals(502, failure.getCode());
        assertEquals(List.of("", "since=v1-old"), queries);

        HeartRouteCatalog recovered = client.fetchRouteCatalog();
        assertEquals("since=v1-old", queries.get(2));
        assertEquals("v1-old", recovered.getRegistryVersion());
        assertEquals(1, recovered.getCount());
        assertEquals("tencent:a", recovered.getModels().get(0).getRouteKey());
    }

    @Test
    void encodesSinceVersionInQueryString() throws IOException {
        List<String> queries = new java.util.concurrent.CopyOnWriteArrayList<>();
        String version = "v1-a b/c+d";
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/api/v1/models/registry", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            queries.add(query == null ? "" : query);
            if (calls.incrementAndGet() == 1) {
                respond(
                        exchange,
                        200,
                        fullCatalog(version, "2026-12-26T00:04:00Z", model("tencent:a", "A", "active", 10, true)));
                return;
            }
            respond(exchange, 200, deltaCatalog(version, "2026-12-26T00:04:00Z", version, "", ""));
        });

        HeartGatewayHttpClient client = client();
        client.fetchRouteCatalog();
        HeartRouteCatalog second = client.fetchRouteCatalog();
        assertEquals("since=v1-a%20b%2Fc%2Bd", queries.get(1));
        assertEquals(version, second.getRegistryVersion());
        assertEquals(1, second.getCount());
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
