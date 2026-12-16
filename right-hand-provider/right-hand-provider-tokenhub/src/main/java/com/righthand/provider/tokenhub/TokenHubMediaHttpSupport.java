package com.righthand.provider.tokenhub;

import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.media.MediaProviderException;
import com.righthand.provider.core.text.TextProviderException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class TokenHubMediaHttpSupport {
    static final String INVALID_RESPONSE = "TOKENHUB_INVALID_RESPONSE";
    static final String EMPTY_RESULT = "TOKENHUB_EMPTY_RESULT";
    static final String TASK_FAILED = "TOKENHUB_MEDIA_TASK_FAILED";
    static final String TASK_CANCELED = "TOKENHUB_MEDIA_TASK_CANCELED";
    static final String TASK_TIMEOUT = "TOKENHUB_MEDIA_TASK_TIMEOUT";
    static final String TASK_POLL_INTERRUPTED = "TOKENHUB_MEDIA_TASK_POLL_INTERRUPTED";
    static final String INVALID_RESPONSE_MESSAGE = "TokenHub returned an invalid response.";
    private static final int MAX_ERROR_CODE_LENGTH = 64;
    private static final int MAX_ERROR_DETAIL_LENGTH = 240;

    @FunctionalInterface
    interface FailureFactory {
        RuntimeException create(String code, String message, Throwable cause, boolean retryable);

        default RuntimeException create(
                String code, String message, Throwable cause, boolean retryable, Duration retryAfter) {
            RuntimeException failure = create(code, message, cause, retryable);
            if (retryAfter == null) {
                return failure;
            }
            if (failure instanceof ImageProviderException image) {
                return new ImageProviderException(
                        image.code(), image.getMessage(), image.getCause(), image.retryable(), retryAfter);
            }
            if (failure instanceof MediaProviderException media) {
                return new MediaProviderException(
                        media.code(), media.getMessage(), media.getCause(), media.retryable(), retryAfter);
            }
            return failure;
        }
    }

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    TokenHubMediaHttpSupport(long connectTimeoutMs, long readTimeoutMs) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
        this.objectMapper = new ObjectMapper();
    }

    String endpoint(String baseUrl, String path, FailureFactory failure) {
        if (!StringUtils.hasText(baseUrl)) {
            throw failure.create(
                    TokenHubErrorMapper.INVALID_REQUEST, "TokenHub base URL is required.", null, false);
        }
        String normalized = baseUrl.trim().replaceAll("/+$", "");
        if (normalized.endsWith("/v1")) {
            normalized = normalized.substring(0, normalized.length() - 3);
        }
        return normalized + path;
    }

    JsonNode postJson(String endpoint, String apiKey, Object body, FailureFactory failure) {
        try {
            return restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(headers -> applyAuthorization(headers, apiKey))
                    .body(body)
                    .exchange((request, response) -> readResponse(response, apiKey, failure));
        } catch (RestClientException exception) {
            throw transportFailure(exception, failure);
        }
    }

    JsonNode getJson(String endpoint, String apiKey, FailureFactory failure) {
        try {
            return restClient.get()
                    .uri(endpoint)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(headers -> applyAuthorization(headers, apiKey))
                    .exchange((request, response) -> readResponse(response, apiKey, failure));
        } catch (RestClientException exception) {
            throw transportFailure(exception, failure);
        }
    }

    private JsonNode readResponse(ClientHttpResponse response, String apiKey, FailureFactory failure)
            throws IOException {
        String responseBody = readBody(response.getBody());
        if (!response.getStatusCode().is2xxSuccessful()) {
            TextProviderException mapped = TokenHubErrorMapper.fromHttpResponse(
                    response.getStatusCode().value(),
                    responseBody,
                    response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
            throw mappedFailure(mapped, apiKey, failure);
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            if (root == null || !root.isObject()) {
                throw invalidResponse(failure, null);
            }
            return root;
        } catch (JacksonException exception) {
            throw invalidResponse(failure, exception);
        }
    }

    static RuntimeException mappedFailure(
            TextProviderException exception, String apiKey, FailureFactory failure) {
        return failure.create(
                exception.code(),
                redact(exception.getMessage(), apiKey),
                exception.getCause(),
                exception.retryable(),
                exception.retryAfter());
    }

    static void throwIfErrorEnvelope(JsonNode root, String apiKey, FailureFactory failure) {
        JsonNode error = root.get("error");
        if (error != null && !error.isNull() && error.isObject()) {
            throw mappedFailure(TokenHubErrorMapper.fromStreamError(error), apiKey, failure);
        }
    }

    static RuntimeException invalidResponse(FailureFactory failure, Throwable cause) {
        return failure.create(INVALID_RESPONSE, INVALID_RESPONSE_MESSAGE, cause, false);
    }

    static RuntimeException emptyResult(FailureFactory failure, String message) {
        return failure.create(EMPTY_RESULT, message, null, false);
    }

    static String taskFailureMessage(String label, String errorCode, String errorDetail) {
        StringBuilder message = new StringBuilder(label);
        if (StringUtils.hasText(errorCode)) {
            message.append(" (code ").append(safeField(errorCode, MAX_ERROR_CODE_LENGTH)).append(')');
        }
        if (StringUtils.hasText(errorDetail)) {
            message.append(": ").append(safeDetail(errorDetail));
        }
        if (message.charAt(message.length() - 1) != '.') {
            message.append('.');
        }
        return message.toString();
    }

    static String errorCode(JsonNode root) {
        if (root == null) {
            return null;
        }
        JsonNode error = root.get("error");
        if (error != null && error.isObject()) {
            String code = text(error, "code");
            if (StringUtils.hasText(code)) {
                return code;
            }
        }
        JsonNode code = root.get("code");
        if (code != null && !code.isNull() && (code.isString() || code.isNumber())) {
            return code.asString();
        }
        return null;
    }

    static String errorDetail(JsonNode root) {
        if (root == null) {
            return null;
        }
        JsonNode error = root.get("error");
        if (error != null && !error.isNull()) {
            if (error.isString()) {
                return error.stringValue();
            }
            String message = text(error, "message");
            if (StringUtils.hasText(message)) {
                return message;
            }
        }
        String message = text(root, "message");
        return StringUtils.hasText(message) ? message : null;
    }

    static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isString() || value.isNumber() || value.isBoolean()) {
            return value.asString();
        }
        return null;
    }

    static Integer integer(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return null;
        }
        return value.asInt();
    }

    static boolean isHttpUrl(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        try {
            URI uri = URI.create(value.trim());
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && StringUtils.hasText(uri.getHost());
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    static void putIfPresent(Map<String, Object> metadata, String key, JsonNode value) {
        if (value != null && !value.isNull()) {
            metadata.put(key, plainValue(value));
        }
    }

    static String parameterText(Map<String, Object> parameters, String key) {
        if (parameters == null) {
            return null;
        }
        Object value = parameters.get(key);
        if (value instanceof String text && StringUtils.hasText(text)) {
            return text.trim();
        }
        return null;
    }

    static Integer parameterInteger(Map<String, Object> parameters, String key) {
        if (parameters == null) {
            return null;
        }
        Object value = parameters.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text && StringUtils.hasText(text)) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return null;
    }

    static Long parameterLong(Map<String, Object> parameters, String key) {
        if (parameters == null) {
            return null;
        }
        Object value = parameters.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && StringUtils.hasText(text)) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return null;
    }

    static Boolean parameterBoolean(Map<String, Object> parameters, String key) {
        if (parameters == null) {
            return null;
        }
        Object value = parameters.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            if ("true".equalsIgnoreCase(text.trim())) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(text.trim())) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    static Object plainValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            Map<String, Object> object = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> property : node.properties()) {
                object.put(property.getKey(), plainValue(property.getValue()));
            }
            return object;
        }
        if (node.isArray()) {
            List<Object> array = new ArrayList<>();
            for (JsonNode element : node) {
                array.add(plainValue(element));
            }
            return array;
        }
        if (node.isString()) {
            return node.stringValue();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isNumber()) {
            return node.numberValue();
        }
        return null;
    }

    static String safeField(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
        if (normalized.length() > maxLength) {
            return normalized.substring(0, maxLength);
        }
        return normalized;
    }

    static String safeDetail(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) <= MAX_ERROR_DETAIL_LENGTH) {
            return normalized;
        }
        int end = normalized.offsetByCodePoints(0, MAX_ERROR_DETAIL_LENGTH - 3);
        return normalized.substring(0, end) + "...";
    }

    private static void applyAuthorization(HttpHeaders headers, String apiKey) {
        if (StringUtils.hasText(apiKey)) {
            headers.setBearerAuth(apiKey);
        }
    }

    private static RuntimeException transportFailure(RestClientException exception, FailureFactory failure) {
        if (exception instanceof ResourceAccessException) {
            return failure.create(
                    TokenHubErrorMapper.UPSTREAM_UNAVAILABLE,
                    "TokenHub request failed (network error: " + exception.getClass().getSimpleName() + ").",
                    exception,
                    true);
        }
        return failure.create(
                TokenHubErrorMapper.REQUEST_FAILED,
                "TokenHub request failed (" + exception.getClass().getSimpleName() + ").",
                exception,
                false);
    }

    private static String redact(String message, String apiKey) {
        if (message == null || !StringUtils.hasText(apiKey) || !message.contains(apiKey)) {
            return message;
        }
        return message.replace(apiKey, "[REDACTED]");
    }

    private static String readBody(InputStream body) throws IOException {
        if (body == null) {
            return "";
        }
        return new String(body.readAllBytes(), StandardCharsets.UTF_8);
    }
}
