package cn.tolim.righthand.application.core.heart;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class HeartGatewayHttpClient {
    private static final int MAX_RESPONSE_BYTES = 8 * 1024 * 1024;

    private final HeartGatewayProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Object catalogLock = new Object();

    /** In-process mirror of the latest effective Heart catalog; rebuildable, never persisted. */
    private volatile HeartRouteCatalog cachedCatalog;

    public record AcceptedGenerationTask(
            String heartTaskId, String pollUrl, String status, String executionMode, JsonNode body) {}

    public record CancelGenerationTaskResult(
            int httpStatus,
            String errorCode,
            String status,
            String previousStatus,
            boolean canceled,
            boolean idempotentReplay,
            JsonNode body) {
        public boolean accepted() {
            return httpStatus == 200 && canceled;
        }

        public boolean notCancelable() {
            return httpStatus == 409 && "task_not_cancelable".equals(errorCode);
        }

        public boolean cancelUnsupported() {
            return httpStatus == 409 && "task_cancel_unsupported".equals(errorCode);
        }
    }

    private record HeartResponse(int statusCode, JsonNode body) {}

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
        synchronized (catalogLock) {
            HeartRouteCatalog cached = cachedCatalog;
            if (cached == null || StrUtil.isBlank(cached.getRegistryVersion())) {
                HeartRouteCatalog full = fetchFullRouteCatalog();
                cachedCatalog = full;
                return copyRouteCatalog(full);
            }
            CatalogDelta delta = fetchRouteCatalogDelta(cached.getRegistryVersion());
            if (delta == null) {
                HeartRouteCatalog full = fetchFullRouteCatalog();
                cachedCatalog = full;
                return copyRouteCatalog(full);
            }
            HeartRouteCatalog merged = mergeRouteCatalog(cached, delta);
            cachedCatalog = merged;
            return copyRouteCatalog(merged);
        }
    }

    private HeartRouteCatalog fetchFullRouteCatalog() {
        URI uri = endpoint("/api/v1/models/registry");
        HttpRequest request = requestBuilder(uri).GET().build();
        return parseRouteCatalog(send(request, "Heart 网关模型路由"));
    }

    public HeartRegistryRevisionDelta fetchRegistryRevisionDelta(int sinceRevision) {
        URI uri = endpoint("/api/v1/models/registry?since=" + sinceRevision);
        HttpRequest request = requestBuilder(uri).GET().build();
        RawHeartResponse response = exchangeRaw(request, "Heart 网关模型路由 revision 增量");
        int status = response.statusCode();
        JsonNode root = response.body();
        String code = root.path("error").path("code").asText("");
        if (status == 410 || status == 422 || status == 501) return null;
        if (status < 200 || status >= 300) {
            log.info(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.1",
                    "Heart 网关模型路由 revision 增量",
                    status,
                    code));
            throw gatewayFailure(code);
        }
        JsonNode changeNodes = root.path("changes");
        int currentRevision = root.path("registry_revision").asInt(-1);
        if (!root.isObject() || currentRevision < 0 || !changeNodes.isArray()) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.1"), 502);
        }
        List<HeartRegistryRevisionDelta.Change> changes = new ArrayList<>();
        for (JsonNode item : changeNodes) {
            if (item == null || !item.isObject()) continue;
            changes.add(new HeartRegistryRevisionDelta.Change(
                    item.path("revision").asInt(0),
                    item.path("route_key").asText(""),
                    item.path("change_type").asText("")));
        }
        return new HeartRegistryRevisionDelta(currentRevision, changes);
    }

    /**
     * Incremental registry read. Returns {@code null} when Heart asks for a full resync
     * (410 since_unknown, or 501 since_not_supported from an older Heart build).
     */
    private CatalogDelta fetchRouteCatalogDelta(String since) {
        URI uri = endpoint("/api/v1/models/registry?since=" + encodeQueryValue(since));
        HttpRequest request = requestBuilder(uri).GET().build();
        RawHeartResponse response = exchangeRaw(request, "Heart 网关模型路由增量");
        int status = response.statusCode();
        JsonNode root = response.body();
        String code = root.path("error").path("code").asText("");
        if (status == 410 && "since_unknown".equals(code)) return null;
        if (status == 501 && "since_not_supported".equals(code)) return null;
        if (status < 200 || status >= 300) {
            log.info(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.1", "Heart 网关模型路由增量", status, code));
            throw gatewayFailure(code);
        }
        JsonNode changes = root.path("changes");
        JsonNode upsertNodes = changes.path("upsert");
        JsonNode removedNodes = changes.path("removed");
        String version = root.path("version").asText("");
        if (!root.isObject() || StrUtil.isBlank(version) || !upsertNodes.isArray() || !removedNodes.isArray()) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.1"), 502);
        }
        List<HeartRouteView> upserts = new ArrayList<>();
        for (JsonNode item : upsertNodes) {
            if (item == null || !item.isObject()) continue;
            upserts.add(parseRouteView(item));
        }
        List<String> removed = new ArrayList<>();
        for (JsonNode item : removedNodes) {
            if (item != null && item.isTextual() && StrUtil.isNotBlank(item.asText())) {
                removed.add(item.asText());
            }
        }
        return new CatalogDelta(root, upserts, removed);
    }

    private RawHeartResponse exchangeRaw(HttpRequest request, String operation) {
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            byte[] body = response.body();
            if (body == null || body.length > MAX_RESPONSE_BYTES) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.4"), 502);
            }
            JsonNode root = objectMapper.createObjectNode();
            if (body.length > 0) {
                try {
                    JsonNode parsed = objectMapper.readTree(body);
                    if (parsed != null && !parsed.isMissingNode() && !parsed.isNull()) root = parsed;
                } catch (IOException ignored) {
                    // Non-JSON error bodies keep the empty object so the HTTP status decides the outcome.
                }
            }
            return new RawHeartResponse(response.statusCode(), root);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.5"), 502);
        } catch (HttpTimeoutException timeout) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    operation,
                    timeout.getClass().getSimpleName()));
            throw taskFailure(TaskErrorCode.UPSTREAM_TIMEOUT, "heart_request_timeout");
        } catch (IOException | IllegalArgumentException failure) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    operation,
                    failure.getClass().getSimpleName()));
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.6"), 502);
        }
    }

    private static String encodeQueryValue(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    private HeartRouteCatalog mergeRouteCatalog(HeartRouteCatalog cached, CatalogDelta delta) {
        JsonNode root = delta.root();
        String version = root.path("version").asText("");
        Map<String, HeartRouteView> byKey = new LinkedHashMap<>();
        for (HeartRouteView view : cached.getModels()) {
            String key = normalizeRouteKey(view.getRouteKey());
            if (!key.isEmpty()) byKey.put(key, view);
        }
        for (HeartRouteView view : delta.upserts()) {
            String key = normalizeRouteKey(view.getRouteKey());
            if (!key.isEmpty()) byKey.put(key, view);
        }
        for (String removed : delta.removed()) {
            byKey.remove(normalizeRouteKey(removed));
        }
        HeartRouteCatalog merged = new HeartRouteCatalog();
        merged.setVersion(version);
        merged.setRegistryVersion(root.path("registry_version").asText(version));
        Integer mergedRevision = root.has("registry_revision")
                ? Integer.valueOf(root.path("registry_revision").asInt())
                : cached.getRegistryRevision();
        merged.setRegistryRevision(mergedRevision);
        merged.setUpdatedAt(root.path("updated_at").asText(null));
        merged.setSource(root.path("source").asText(""));
        merged.setDegraded(root.path("degraded").asBoolean(false));
        merged.setDegradationReason(root.path("degradation_reason").asText(null));
        merged.setRoutingEnabled(root.path("routing_enabled").asBoolean(false));
        merged.setStrategy(root.path("strategy").asText(""));
        List<HeartRouteView> models = new ArrayList<>(byKey.values());
        merged.setModels(models);
        merged.setCount(models.size());
        return merged;
    }

    private static String normalizeRouteKey(String routeKey) {
        return routeKey == null ? "" : routeKey.trim().toLowerCase(Locale.ROOT);
    }

    private static HeartRouteCatalog copyRouteCatalog(HeartRouteCatalog source) {
        HeartRouteCatalog copy = new HeartRouteCatalog();
        copy.setVersion(source.getVersion());
        copy.setRegistryVersion(source.getRegistryVersion());
        copy.setRegistryRevision(source.getRegistryRevision());
        copy.setUpdatedAt(source.getUpdatedAt());
        copy.setSource(source.getSource());
        copy.setDegraded(source.isDegraded());
        copy.setDegradationReason(source.getDegradationReason());
        copy.setRoutingEnabled(source.isRoutingEnabled());
        copy.setStrategy(source.getStrategy());
        copy.setModels(new ArrayList<>(source.getModels()));
        copy.setCount(source.getModels().size());
        return copy;
    }

    private record RawHeartResponse(int statusCode, JsonNode body) {}

    private record CatalogDelta(JsonNode root, List<HeartRouteView> upserts, List<String> removed) {}

    private HeartRouteCatalog parseRouteCatalog(JsonNode root) {
        JsonNode modelsNode = root.path("models");
        if (!modelsNode.isArray()) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.1"), 502);
        }
        HeartRouteCatalog catalog = new HeartRouteCatalog();
        catalog.setVersion(root.path("version").asText(""));
        catalog.setRegistryVersion(root.path("registry_version").asText(catalog.getVersion()));
        catalog.setRegistryRevision(
                root.has("registry_revision")
                        ? Integer.valueOf(root.path("registry_revision").asInt())
                        : null);
        catalog.setUpdatedAt(root.path("updated_at").asText(null));
        catalog.setSource(root.path("source").asText(""));
        catalog.setDegraded(root.path("degraded").asBoolean(false));
        catalog.setDegradationReason(root.path("degradation_reason").asText(null));
        catalog.setRoutingEnabled(root.path("routing_enabled").asBoolean(false));
        catalog.setStrategy(root.path("strategy").asText(""));
        List<HeartRouteView> models = new ArrayList<>();
        for (JsonNode item : modelsNode) {
            if (item == null || !item.isObject()) continue;
            models.add(parseRouteView(item));
        }
        catalog.setModels(models);
        catalog.setCount(models.size());
        return catalog;
    }

    private HeartRouteView parseRouteView(JsonNode item) {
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
        return view;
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
            JsonNode root = exchange(request, operation).body();
            if (root.has("error")) {
                String code = root.path("error").path("code").asText("");
                log.info(Messages.get("log.application_core.heart.heart_gateway_http_client.2", operation, code));
                throw gatewayFailure(code);
            }
            return root;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.5"), 502);
        } catch (HttpTimeoutException timeout) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    operation,
                    timeout.getClass().getSimpleName()));
            throw taskFailure(TaskErrorCode.UPSTREAM_TIMEOUT, "heart_request_timeout");
        } catch (IOException | IllegalArgumentException failure) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    operation,
                    failure.getClass().getSimpleName()));
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.6"), 502);
        }
    }

    private HeartResponse exchange(HttpRequest request, String operation) throws IOException, InterruptedException {
        HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        byte[] body = response.body();
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String code = errorCode(body);
            log.info(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.1", operation, response.statusCode(), code));
            throw gatewayFailure(code);
        }
        if (body == null || body.length > MAX_RESPONSE_BYTES) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.4"), 502);
        }
        JsonNode root = objectMapper.readTree(body);
        if (root == null || !root.isObject()) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.1"), 502);
        }
        return new HeartResponse(response.statusCode(), root);
    }

    private static ServiceException gatewayFailure(String code) {
        TaskErrorCode taskErrorCode = switch (StrUtil.blankToDefault(code, "").toLowerCase(java.util.Locale.ROOT)) {
            case "provider_timeout" -> TaskErrorCode.UPSTREAM_TIMEOUT;
            case "provider_job_failed", "provider_http_error", "provider_unavailable" ->
                TaskErrorCode.UPSTREAM_SERVER_ERROR;
            case "provider_auth_error" -> TaskErrorCode.UPSTREAM_AUTH_INVALID;
            case "provider_rate_limited" -> TaskErrorCode.UPSTREAM_RATE_LIMITED;
            default -> null;
        };
        ServiceException failure =
                new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.3"), 502);
        if (taskErrorCode != null) {
            failure.setTaskErrorJson(TaskErrorSnapshot.write(TaskErrorResult.of(taskErrorCode, code)));
        }
        return failure;
    }

    private static ServiceException taskFailure(TaskErrorCode code, String rawMessage) {
        return new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.3"), 502)
                .setTaskErrorJson(TaskErrorSnapshot.write(TaskErrorResult.of(code, rawMessage)));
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

    /**
     * Submits a Heart generation task with {@code async_mode=true}. Only HTTP 202 with a queued
     * task identity is an acceptance; a 202 is never treated as a finished generation result.
     */
    public AcceptedGenerationTask acceptGenerationTask(Object payload, String idempotencyKey) {
        URI uri = endpoint("/api/v1/generation/tasks");
        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest.Builder builder = requestBuilder(uri)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json");
            if (StrUtil.isNotBlank(idempotencyKey)) {
                builder.header("Idempotency-Key", idempotencyKey.trim());
            }
            HttpRequest request =
                    builder.POST(HttpRequest.BodyPublishers.ofString(json)).build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            byte[] responseBody = response.body();
            String responseCode = errorCode(responseBody);
            if (response.statusCode() == 409 && "async_generation_unavailable".equals(responseCode)) {
                // Heart is still on the synchronous task engine: caller falls back to the legacy sync path.
                return null;
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.info(Messages.get(
                        "log.application_core.heart.heart_gateway_http_client.1",
                        "Heart 异步生成受理",
                        response.statusCode(),
                        responseCode));
                throw gatewayFailure(responseCode);
            }
            if (response.statusCode() != 202 || responseBody == null || responseBody.length > MAX_RESPONSE_BYTES) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.8"), 502);
            }
            JsonNode root = objectMapper.readTree(responseBody);
            if (root == null || !root.isObject() || root.has("error")) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.8"), 502);
            }
            String heartTaskId = root.path("task_id").asText("");
            String pollUrl = root.path("poll_url").asText("");
            String status = root.path("status").asText("");
            if (StrUtil.isBlank(heartTaskId) || !"queued".equalsIgnoreCase(status) || StrUtil.isBlank(pollUrl)) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.8"), 502);
            }
            return new AcceptedGenerationTask(
                    heartTaskId, pollUrl, status, root.path("execution_mode").asText(""), root);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.5"), 502);
        } catch (HttpTimeoutException timeout) {
            throw taskTimeout(timeout, "Heart 异步生成受理");
        } catch (IOException | IllegalArgumentException failure) {
            throw connectionFailure(failure, "Heart 异步生成受理");
        }
    }

    public JsonNode getGenerationTask(String heartTaskId) {
        URI uri = endpoint("/api/v1/tasks/" + validatedHeartTaskId(heartTaskId));
        HttpRequest request = requestBuilder(uri)
                .timeout(Duration.ofMillis(Math.max(100, properties.getAsyncTaskPollTimeoutMillis())))
                .GET()
                .build();
        try {
            return exchange(request, "Heart 任务状态查询").body();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.5"), 502);
        } catch (HttpTimeoutException timeout) {
            throw taskTimeout(timeout, "Heart 任务状态查询");
        } catch (IOException | IllegalArgumentException failure) {
            throw connectionFailure(failure, "Heart 任务状态查询");
        }
    }

    private static String validatedHeartTaskId(String heartTaskId) {
        if (heartTaskId != null && heartTaskId.matches("[A-Za-z0-9_-]{1,100}")) return heartTaskId;
        throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.9"), 502);
    }

    public CancelGenerationTaskResult cancelGenerationTask(String heartTaskId) {
        URI uri = endpoint("/api/v1/tasks/" + validatedHeartTaskId(heartTaskId) + "/cancel");
        HttpRequest request = requestBuilder(uri)
                .timeout(Duration.ofMillis(Math.max(100, properties.getRequestTimeoutMillis())))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            int httpStatus = response.statusCode();
            byte[] responseBody = response.body();
            String code = errorCode(responseBody);
            if (httpStatus == 409 && ("task_not_cancelable".equals(code) || "task_cancel_unsupported".equals(code))) {
                return new CancelGenerationTaskResult(httpStatus, code, null, null, false, false, null);
            }
            if (httpStatus < 200 || httpStatus >= 300) {
                log.info(Messages.get(
                        "log.application_core.heart.heart_gateway_http_client.1", "Heart 任务取消", httpStatus, code));
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.heart.heart_gateway_http_client.11",
                                httpStatus,
                                StrUtil.blankToDefault(code, "unknown")),
                        502);
            }
            if (responseBody == null || responseBody.length > MAX_RESPONSE_BYTES) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.4"), 502);
            }
            JsonNode root = objectMapper.readTree(responseBody);
            if (root == null || !root.isObject() || root.has("error")) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_gateway_http_client.10"), 502);
            }
            return new CancelGenerationTaskResult(
                    httpStatus,
                    null,
                    root.path("status").asText(""),
                    root.path("previous_status").asText(null),
                    root.path("canceled").asBoolean(false),
                    root.path("idempotent_replay").asBoolean(false),
                    root);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.5"), 502);
        } catch (HttpTimeoutException timeout) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    "Heart 任务取消",
                    timeout.getClass().getSimpleName()));
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.12"), 502);
        } catch (IOException | IllegalArgumentException failure) {
            log.warn(Messages.get(
                    "log.application_core.heart.heart_gateway_http_client.3",
                    "Heart 任务取消",
                    failure.getClass().getSimpleName()));
            throw new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.12"), 502);
        }
    }

    private ServiceException taskTimeout(HttpTimeoutException timeout, String operation) {
        log.warn(Messages.get(
                "log.application_core.heart.heart_gateway_http_client.3",
                operation,
                timeout.getClass().getSimpleName()));
        return taskFailure(TaskErrorCode.UPSTREAM_TIMEOUT, "heart_request_timeout");
    }

    private ServiceException connectionFailure(Exception failure, String operation) {
        log.warn(Messages.get(
                "log.application_core.heart.heart_gateway_http_client.3",
                operation,
                failure.getClass().getSimpleName()));
        return new ServiceException(Messages.get("error.application_core.heart.heart_gateway_http_client.6"), 502);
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
