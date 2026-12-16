package com.righthand.sandbox.infrastructure.tencent;

import com.righthand.sandbox.config.SandboxSettings;
import com.righthand.sandbox.domain.SandboxDomainException;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class E2bSandboxControlPlane implements TencentSandboxControlPlane {
    private static final int MAX_REMOTE_MESSAGE_LENGTH = 240;
    private final SandboxSettings settings;
    private final SandboxApiKeyProvider apiKeys;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public E2bSandboxControlPlane(
            SandboxSettings settings, SandboxApiKeyProvider apiKeys, ObjectMapper objectMapper) {
        this.settings = settings;
        this.apiKeys = apiKeys;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.min(settings.requestTimeoutMs(), 10_000L)))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public TencentSandboxInfo createSandbox(String template, int timeoutSeconds) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("templateID", template);
        body.put("timeout", timeoutSeconds);
        HttpResponse<String> response = postControl("/v2/sandboxes", body);
        ensureSuccessful(response);
        JsonNode root = parseObject(response.body());
        return toInfo(root, requiredText(root, "sandboxID"));
    }

    @Override
    public TencentSandboxInfo getSandbox(String sandboxId) {
        HttpResponse<String> response = sendControl(controlRequest(sandboxPath(sandboxId)).GET().build());
        ensureSuccessful(response);
        JsonNode root = parseObject(response.body());
        return toInfo(root, fallback(optionalText(root, "sandboxID"), sandboxId));
    }

    @Override
    public boolean killSandbox(String sandboxId) {
        HttpResponse<String> response = sendControl(controlRequest(sandboxPath(sandboxId)).DELETE().build());
        if (response.statusCode() == 404) {
            return false;
        }
        ensureSuccessful(response);
        return true;
    }

    @Override
    public void pauseSandbox(String sandboxId) {
        HttpResponse<String> response = postControl(sandboxPath(sandboxId) + "/pause", Map.of());
        ensureSuccessful(response);
    }

    @Override
    public Optional<TencentSandboxInfo> resumeSandbox(String sandboxId, int timeoutSeconds) {
        Map<String, Object> body = Map.of("timeout", timeoutSeconds);
        String path = "/v2/sandboxes/" + encodePathSegment(sandboxId) + "/connect";
        HttpResponse<String> response = postControl(path, body);
        if (response.statusCode() == 404 || response.statusCode() == 405) {
            response = postControl(sandboxPath(sandboxId) + "/resume", body);
        }
        ensureSuccessful(response);
        if (!StringUtils.hasText(response.body())) {
            return Optional.empty();
        }
        JsonNode root = parseObject(response.body());
        return Optional.of(toInfo(root, fallback(optionalText(root, "sandboxID"), sandboxId)));
    }

    @Override
    public void setTimeout(String sandboxId, int timeoutSeconds) {
        HttpResponse<String> response = postControl(
                sandboxPath(sandboxId) + "/timeout", Map.of("timeout", timeoutSeconds));
        ensureSuccessful(response);
    }

    private HttpResponse<String> postControl(String path, Object body) {
        HttpRequest request = controlRequest(path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(writeJson(body), StandardCharsets.UTF_8))
                .build();
        return sendControl(request);
    }

    private HttpRequest.Builder controlRequest(String path) {
        return HttpRequest.newBuilder(URI.create(settings.apiBaseUrl() + path))
                .timeout(Duration.ofMillis(settings.requestTimeoutMs()))
                .header("X-API-KEY", apiKeys.requireApiKey())
                .header("Accept", "application/json");
    }

    private HttpResponse<String> sendControl(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException exception) {
            throw new SandboxDomainException("SANDBOX_TIMEOUT", "The sandbox provider request timed out.", exception);
        } catch (IOException exception) {
            throw new SandboxDomainException("SANDBOX_UNAVAILABLE", "The sandbox provider could not be reached.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new SandboxDomainException(
                    "SANDBOX_UNAVAILABLE", "The sandbox provider request was interrupted.", exception);
        }
    }

    private static String sandboxPath(String sandboxId) {
        return "/sandboxes/" + encodePathSegment(sandboxId);
    }

    private static String encodePathSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private void ensureSuccessful(HttpResponse<String> response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw remoteFailure(response.statusCode(), response.body());
        }
    }

    private RuntimeException remoteFailure(int statusCode, String responseBody) {
        if (statusCode == 404) {
            return new NotFoundException("SANDBOX_REMOTE_NOT_FOUND", "The sandbox was not found by the provider.");
        }
        if (statusCode == 409) {
            return new ConflictException("SANDBOX_REMOTE_CONFLICT", "The sandbox provider reported a state conflict.");
        }
        if (statusCode == 400 || statusCode == 422) {
            String message = remoteMessage(responseBody);
            if (message == null) {
                return new SandboxDomainException("SANDBOX_UPSTREAM_REJECTED", "The sandbox provider rejected the request.");
            }
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_REJECTED", "The sandbox provider rejected the request: " + message);
        }
        if (statusCode == 401 || statusCode == 403) {
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_AUTH_FAILED", "The sandbox provider rejected the configured credentials.");
        }
        if (statusCode == 429) {
            return new SandboxDomainException(
                    "SANDBOX_RATE_LIMITED", "The sandbox provider rate limit was reached. Retry later.");
        }
        if (statusCode >= 500) {
            return new SandboxDomainException(
                    "SANDBOX_UPSTREAM_UNAVAILABLE", "The sandbox provider is unavailable (HTTP " + statusCode + ").");
        }
        return new SandboxDomainException(
                "SANDBOX_UPSTREAM_ERROR", "The sandbox provider returned HTTP " + statusCode + ".");
    }

    private String remoteMessage(String responseBody) {
        if (!StringUtils.hasText(responseBody)) {
            return null;
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(responseBody);
        } catch (JacksonException exception) {
            return null;
        }
        if (root == null || !root.isObject()) {
            return null;
        }
        String message = stringOrNull(root.get("message"));
        if (message == null) {
            JsonNode error = root.get("error");
            if (error != null && error.isString()) {
                message = error.stringValue();
            } else if (error != null && error.isObject()) {
                message = stringOrNull(error.get("message"));
                if (message == null) {
                    message = stringOrNull(error.get("code"));
                }
            }
        }
        if (message == null) {
            return null;
        }
        String cleaned = message.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').strip();
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > MAX_REMOTE_MESSAGE_LENGTH
                ? cleaned.substring(0, MAX_REMOTE_MESSAGE_LENGTH) + "..."
                : cleaned;
    }

    private JsonNode parseObject(String body) {
        if (!StringUtils.hasText(body)) {
            throw new SandboxDomainException("SANDBOX_INVALID_RESPONSE", "Sandbox provider returned an empty response.");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (JacksonException exception) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "Sandbox provider returned an invalid response.", exception);
        }
        if (root == null || !root.isObject()) {
            throw new SandboxDomainException("SANDBOX_INVALID_RESPONSE", "Sandbox provider response must be a JSON object.");
        }
        return root;
    }

    private TencentSandboxInfo toInfo(JsonNode root, String sandboxId) {
        Instant expiresAt = parseInstant(root.get("expiresAt"));
        if (expiresAt == null) {
            expiresAt = parseInstant(root.get("endAt"));
        }
        return new TencentSandboxInfo(
                sandboxId,
                optionalText(root, "templateID"),
                optionalText(root, "envdVersion"),
                optionalText(root, "envdAccessToken"),
                optionalText(root, "trafficAccessToken"),
                optionalText(root, "domain"),
                optionalText(root, "state"),
                expiresAt);
    }

    private String requiredText(JsonNode root, String field) {
        String value = optionalText(root, field);
        if (value == null) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "Sandbox provider response is missing " + field + ".");
        }
        return value;
    }

    private String optionalText(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isString()) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "Sandbox provider field " + field + " must be a string.");
        }
        String value = node.stringValue();
        return StringUtils.hasText(value) ? value : null;
    }

    private static String stringOrNull(JsonNode node) {
        return node != null && node.isString() ? node.stringValue() : null;
    }

    private static String fallback(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static Instant parseInstant(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isString()) {
            throw new SandboxDomainException(
                    "SANDBOX_INVALID_RESPONSE", "Sandbox provider timestamp fields must be strings.");
        }
        String value = node.stringValue();
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException ignored) {
            try {
                return Instant.parse(value);
            } catch (DateTimeParseException ignoredAgain) {
                return null;
            }
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Sandbox request could not be serialized.", exception);
        }
    }
}
