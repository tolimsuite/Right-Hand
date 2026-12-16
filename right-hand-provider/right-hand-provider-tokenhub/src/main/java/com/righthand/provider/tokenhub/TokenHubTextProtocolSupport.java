package com.righthand.provider.tokenhub;

import com.righthand.provider.core.text.StreamCancellationToken;
import com.righthand.provider.core.text.TextProviderException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class TokenHubTextProtocolSupport {
    static final String INVALID_RESPONSE_MESSAGE = "TokenHub returned an invalid response.";
    static final String EMPTY_RESULT_MESSAGE = "Text provider returned no content.";
    static final String STREAM_INTERRUPTED_MESSAGE = "Text provider stream ended before completion.";
    static final String STREAM_CANCELLED_MESSAGE = "Text provider stream was cancelled.";

    private TokenHubTextProtocolSupport() {
    }

    record SseEvent(String name, String data) {
    }

    @FunctionalInterface
    interface SseEventConsumer {
        boolean consume(SseEvent event);
    }

    static boolean readEventStream(
            InputStream body, StreamCancellationToken cancellationToken, SseEventConsumer consumer)
            throws IOException {
        checkCancelled(cancellationToken);
        cancellationToken.onCancel(body::close);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            String eventName = null;
            StringBuilder data = new StringBuilder();
            boolean hasData = false;
            while (true) {
                checkCancelled(cancellationToken);
                String line = reader.readLine();
                if (line == null) {
                    break;
                }
                if (line.isEmpty()) {
                    if (hasData) {
                        if (consumer.consume(new SseEvent(eventName, data.toString()))) {
                            return true;
                        }
                        data.setLength(0);
                        hasData = false;
                    }
                    eventName = null;
                    continue;
                }
                if (line.startsWith(":")) {
                    continue;
                }
                int colon = line.indexOf(':');
                String field = colon < 0 ? line : line.substring(0, colon);
                String value = colon < 0 ? "" : line.substring(colon + 1);
                if (value.startsWith(" ")) {
                    value = value.substring(1);
                }
                if ("event".equals(field)) {
                    eventName = value;
                } else if ("data".equals(field)) {
                    if (hasData) {
                        data.append('\n');
                    }
                    data.append(value);
                    hasData = true;
                }
            }
            if (hasData && consumer.consume(new SseEvent(eventName, data.toString()))) {
                return true;
            }
        } catch (IOException exception) {
            if (cancellationToken.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw cancelledStream(exception);
            }
            throw exception;
        }
        return false;
    }

    static String endpoint(String baseUrl, String path) {
        if (!StringUtils.hasText(baseUrl)) {
            throw new TextProviderException(TokenHubErrorMapper.INVALID_REQUEST, "TokenHub base URL is required.");
        }
        String normalized = baseUrl.trim().replaceAll("/+$", "");
        if (!normalized.endsWith("/v1")) {
            normalized = normalized + "/v1";
        }
        return normalized + path;
    }

    static JsonNode readJson(ObjectMapper objectMapper, String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw invalidResponse(exception);
        }
    }

    static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isString()) {
            return null;
        }
        return value.stringValue();
    }

    static long longValue(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return 0L;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return 0L;
        }
        return value.longValue();
    }

    static int intValue(JsonNode node, String field, int fallback) {
        if (node == null || !node.isObject()) {
            return fallback;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return fallback;
        }
        return value.intValue();
    }

    static TextProviderException invalidResponse(Throwable cause) {
        if (cause == null) {
            return new TextProviderException("PROVIDER_INVALID_RESPONSE", INVALID_RESPONSE_MESSAGE);
        }
        return new TextProviderException("PROVIDER_INVALID_RESPONSE", INVALID_RESPONSE_MESSAGE, cause);
    }

    static TextProviderException emptyResult() {
        return new TextProviderException("PROVIDER_EMPTY_RESULT", EMPTY_RESULT_MESSAGE);
    }

    static TextProviderException interruptedStream() {
        return new TextProviderException("PROVIDER_STREAM_INTERRUPTED", STREAM_INTERRUPTED_MESSAGE);
    }

    static TextProviderException cancelledStream(Throwable cause) {
        if (cause == null) {
            return new TextProviderException("PROVIDER_STREAM_CANCELLED", STREAM_CANCELLED_MESSAGE);
        }
        return new TextProviderException("PROVIDER_STREAM_CANCELLED", STREAM_CANCELLED_MESSAGE, cause);
    }

    static void checkCancelled(StreamCancellationToken cancellationToken) {
        if (cancellationToken.isCancelled() || Thread.currentThread().isInterrupted()) {
            throw cancelledStream(null);
        }
    }

    static TextProviderException transportFailure(RestClientException exception) {
        if (exception instanceof ResourceAccessException) {
            return new TextProviderException(
                    TokenHubErrorMapper.UPSTREAM_UNAVAILABLE,
                    "TokenHub request failed (network error: " + exception.getClass().getSimpleName() + ").",
                    exception,
                    true);
        }
        return new TextProviderException(
                TokenHubErrorMapper.REQUEST_FAILED,
                "TokenHub request failed (" + exception.getClass().getSimpleName() + ").",
                exception,
                false);
    }

    static TextProviderException redactApiKey(TextProviderException exception, String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            return exception;
        }
        String message = exception.getMessage();
        if (message == null || !message.contains(apiKey)) {
            return exception;
        }
        return new TextProviderException(
                exception.code(),
                message.replace(apiKey, "[REDACTED]"),
                exception.getCause(),
                exception.retryable(),
                exception.retryAfter());
    }

    static String readBody(InputStream body) throws IOException {
        if (body == null) {
            return "";
        }
        return new String(body.readAllBytes(), StandardCharsets.UTF_8);
    }

    static void applyExtraParameters(Map<String, Object> body, Map<String, Object> extraParameters) {
        if (extraParameters == null || extraParameters.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : extraParameters.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                body.put(entry.getKey(), entry.getValue());
            }
        }
    }

    static Object toolChoiceValue(ObjectMapper objectMapper, String toolChoice) {
        if (!StringUtils.hasText(toolChoice)) {
            return null;
        }
        String trimmed = toolChoice.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                return objectMapper.readTree(trimmed);
            } catch (JacksonException exception) {
                return trimmed;
            }
        }
        return trimmed;
    }
}
