package cn.tolim.righthand.application.core.heart;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class HeartGatewayHttpClient {
    private static final int MAX_RESPONSE_BYTES = 8 * 1024 * 1024;

    private final HeartGatewayProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HeartGatewayHttpClient(HeartGatewayProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(Math.max(100, properties.getConnectTimeoutMillis())))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public HeartRouteCatalog fetchRouteCatalog() {
        URI uri = endpoint("/api/v1/models/registry");
        HttpRequest request = requestBuilder(uri).GET().build();
        return parseRouteCatalog(send(request, "Heart 网关模型路由"));
    }

    private HeartRouteCatalog parseRouteCatalog(JsonNode root) {
        JsonNode modelsNode = root.path("models");
        if (!modelsNode.isArray()) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.1"), 502);
        }
        HeartRouteCatalog catalog = new HeartRouteCatalog();
        catalog.setVersion(root.path("version").asText(""));
        catalog.setSource(root.path("source").asText(""));
        catalog.setDegraded(root.path("degraded").asBoolean(false));
        catalog.setDegradationReason(root.path("degradation_reason").asText(null));
        catalog.setRoutingEnabled(root.path("routing_enabled").asBoolean(false));
        catalog.setStrategy(root.path("strategy").asText(""));
        List<HeartRouteView> models = new ArrayList<>();
        for (JsonNode item : modelsNode) {
            if (item == null || !item.isObject()) continue;
            HeartRouteView view = new HeartRouteView();
            view.setRouteKey(item.path("route_key").asText(null));
            view.setProvider(item.path("provider").asText(""));
            view.setVendor(item.path("vendor").asText(null));
            view.setHarnessProduct(item.path("harness_product").asText(null));
            view.setModelName(item.path("model_name").asText(""));
            view.setDisplayName(item.path("display_name").asText(null));
            view.setSourceUrls(item.get("sourceUrls"));
            view.setStatus(item.path("status").asText(""));
            view.setPriority(
                    item.has("priority") && item.get("priority").isNumber()
                            ? item.get("priority").asInt()
                            : null);
            view.setRegion(item.path("region").asText(null));
            view.setVersion(item.path("version").asText(null));
            view.setCapabilities(item.get("capabilities"));
            view.setCapabilityDefinitions(item.get("capability_definitions"));
            view.setPrice(item.get("price"));
            view.setRateLimit(item.get("rate_limit"));
            view.setModality(item.path("modality").asText(null));
            view.setTask(item.path("task").asText(null));
            view.setAvailability(item.path("availability").asText(null));
            applyCapabilityLimits(view, item.get("capabilities"));
            JsonNode upstream = item.get("upstream");
            view.setRelayReady(item.path("relay_ready").asBoolean(false) || upstream != null && upstream.isObject());
            models.add(view);
        }
        catalog.setModels(models);
        catalog.setCount(models.size());
        return catalog;
    }

    private static void applyCapabilityLimits(HeartRouteView view, JsonNode capabilities) {
        if (capabilities == null || !capabilities.isObject()) return;
        view.setMaxDurationSeconds(durationSeconds(capabilities.get("max_duration_ms")));
        view.setMinDurationSeconds(durationSeconds(capabilities.get("min_duration_ms")));
        view.setResolutions(textList(capabilities.get("resolutions")));
        view.setAspectRatios(textList(capabilities.get("aspect_ratios")));
        view.setDimensions(intList(capabilities.get("dimensions")));
        view.setContextLength(intOrNull(capabilities.get("context_length")));
        view.setSupportsAudio(booleanOrNull(capabilities.get("supports_audio")));
        view.setSupportsReferenceImage(booleanOrNull(capabilities.get("supports_reference_image")));
        view.setSupportsFirstLastFrame(booleanOrNull(capabilities.get("supports_first_last_frame")));
    }

    private static Long durationSeconds(JsonNode node) {
        if (node == null || !node.isNumber()) return null;
        long millis = node.asLong();
        return millis > 0 ? (millis + 999L) / 1000L : null;
    }

    private static List<String> textList(JsonNode node) {
        if (node == null || !node.isArray()) return List.of();
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (item.isTextual()) values.add(item.asText());
        }
        return List.copyOf(values);
    }

    private static List<Integer> intList(JsonNode node) {
        if (node == null || !node.isArray()) return List.of();
        List<Integer> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (item.isNumber()) values.add(item.asInt());
        }
        return List.copyOf(values);
    }

    private static Integer intOrNull(JsonNode node) {
        return node != null && node.isNumber() ? node.asInt() : null;
    }

    private static Boolean booleanOrNull(JsonNode node) {
        return node != null && node.isBoolean() ? node.asBoolean() : null;
    }

    private Duration generationTimeout() {
        return Duration.ofMillis(
                Math.max(100, Math.max(properties.getRequestTimeoutMillis(), properties.getGenerationTimeoutMillis())));
    }

    private HttpRequest.Builder requestBuilder(URI uri) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(Math.max(100, properties.getRequestTimeoutMillis())))
                .header("Accept", "application/json")
                .header("X-Tenant-Id", serviceTenantId());
        String token = properties.getServiceToken();
        if (StrUtil.isBlank(token)) {
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.5"), 500);
        }
        builder.header("Authorization", "Bearer " + token.trim());
        return builder;
    }

    private String serviceTenantId() {
        String tenantId = properties.getTenantId();
        if (StrUtil.isBlank(tenantId))
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.2"), 500);
        return tenantId.trim();
    }

    private URI endpoint(String path) {
        if (!properties.isEnabled())
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.3"), 500);
        String baseUrl = properties.getBaseUrl();
        if (StrUtil.isBlank(baseUrl))
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.4"), 500);
        try {
            URI base = URI.create(baseUrl.trim());
            String scheme = base.getScheme();
            if (scheme == null
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    || base.getHost() == null
                    || base.getRawUserInfo() != null
                    || base.getRawQuery() != null
                    || base.getRawFragment() != null) {
                throw new IllegalArgumentException("invalid base url");
            }
            String basePath = base.getPath() == null ? "" : base.getPath();
            if (basePath.endsWith("/")) basePath = basePath.substring(0, basePath.length() - 1);
            StringBuilder url = new StringBuilder()
                    .append(scheme)
                    .append("://")
                    .append(base.getRawAuthority())
                    .append(basePath)
                    .append(path);
            return URI.create(url.toString());
        } catch (IllegalArgumentException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.6"), 500);
        }
    }

    private JsonNode send(HttpRequest request, String operation) {
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            byte[] body = response.body();
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.info(Messages.get(
                        "log.application_core.heart.heart_gateway_http_client.1",
                        operation,
                        response.statusCode(),
                        errorCode(body)));
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.3"), 502);
            }
            if (body == null || body.length > MAX_RESPONSE_BYTES) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.4"), 502);
            }
            JsonNode root = objectMapper.readTree(body);
            if (root == null || !root.isObject()) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.1"), 502);
            }
            if (root.has("error")) {
                log.info(Messages.get(
                        "log.application_core.heart.heart_gateway_http_client.2",
                        operation,
                        root.path("error").path("code").asText("")));
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.3"), 502);
            }
            return root;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.5"), 502);
        } catch (IOException | IllegalArgumentException failure) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    operation,
                    failure.getClass().getSimpleName()));
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.6"), 502);
        }
    }

    /** HTTP outcome of a test-only Heart generation call, including the error body for diagnostics. */
    public record GenerationTestResponse(int statusCode, JsonNode body) {}

    /**
     * Sends a test generation request and returns the gateway's status and JSON body even for 4xx/5xx errors,
     * so the admin model verification can report the real reason (routing, capability or upstream).
     */
    public GenerationTestResponse createGenerationTaskForTest(Object payload, String idempotencyKey) {
        URI uri = endpoint("/api/v1/generation/tasks");
        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest.Builder builder = requestBuilder(uri)
                    .timeout(generationTimeout())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json");
            if (StrUtil.isNotBlank(idempotencyKey)) {
                builder.header("Idempotency-Key", idempotencyKey.trim());
            }
            HttpResponse<byte[]> response = httpClient.send(
                    builder.POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            byte[] bytes = response.body();
            JsonNode body = null;
            if (bytes != null && bytes.length > 0 && bytes.length <= MAX_RESPONSE_BYTES) {
                try {
                    body = objectMapper.readTree(bytes);
                } catch (IOException ignored) {
                    // Keep body null; the caller reports HTTP status + empty/non-JSON response.
                }
            }
            return new GenerationTestResponse(response.statusCode(), body);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.5"), 502);
        } catch (IOException | IllegalArgumentException failure) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    "Heart 模型验证",
                    failure.getClass().getSimpleName()));
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.6"), 502);
        }
    }

    public JsonNode createGenerationTask(Object payload, String idempotencyKey) {
        URI uri = endpoint("/api/v1/generation/tasks");
        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest.Builder builder = requestBuilder(uri)
                    .timeout(generationTimeout())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json");
            if (StrUtil.isNotBlank(idempotencyKey)) {
                builder.header("Idempotency-Key", idempotencyKey.trim());
            }
            HttpRequest request =
                    builder.POST(HttpRequest.BodyPublishers.ofString(json)).build();
            return send(request, "Heart 完整 AI 编排");
        } catch (IOException failure) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.7"), 500);
        }
    }

    private String errorCode(byte[] body) {
        if (body == null || body.length == 0) return "";
        try {
            JsonNode root = objectMapper.readTree(body);
            return root == null ? "" : root.path("error").path("code").asText("");
        } catch (IOException ignored) {
            return "";
        }
    }
}
