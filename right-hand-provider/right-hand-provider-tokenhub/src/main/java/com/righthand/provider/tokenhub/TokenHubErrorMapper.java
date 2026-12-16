package com.righthand.provider.tokenhub;

import com.righthand.provider.core.text.TextProviderException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class TokenHubErrorMapper {
    public static final String AUTH_FAILED = "TOKENHUB_AUTH_FAILED";
    public static final String PERMISSION_DENIED = "TOKENHUB_PERMISSION_DENIED";
    public static final String INSUFFICIENT_BALANCE = "TOKENHUB_INSUFFICIENT_BALANCE";
    public static final String MODEL_NOT_FOUND = "TOKENHUB_MODEL_NOT_FOUND";
    public static final String INVALID_REQUEST = "TOKENHUB_INVALID_REQUEST";
    public static final String RATE_LIMITED = "TOKENHUB_RATE_LIMITED";
    public static final String CONTENT_FILTERED = "TOKENHUB_CONTENT_FILTERED";
    public static final String UPSTREAM_UNAVAILABLE = "TOKENHUB_UPSTREAM_UNAVAILABLE";
    public static final String REQUEST_FAILED = "TOKENHUB_REQUEST_FAILED";

    static final int MAX_ERROR_MESSAGE_LENGTH = 240;
    private static final int MAX_CODE_LENGTH = 64;
    private static final int MAX_REQUEST_ID_LENGTH = 128;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final ErrorClassification AUTH = new ErrorClassification(AUTH_FAILED, false);
    private static final ErrorClassification PERMISSION = new ErrorClassification(PERMISSION_DENIED, false);
    private static final ErrorClassification BALANCE = new ErrorClassification(INSUFFICIENT_BALANCE, false);
    private static final ErrorClassification MODEL = new ErrorClassification(MODEL_NOT_FOUND, false);
    private static final ErrorClassification INVALID = new ErrorClassification(INVALID_REQUEST, false);
    private static final ErrorClassification RATE_LIMIT = new ErrorClassification(RATE_LIMITED, true);
    private static final ErrorClassification FILTERED = new ErrorClassification(CONTENT_FILTERED, false);
    private static final ErrorClassification UPSTREAM = new ErrorClassification(UPSTREAM_UNAVAILABLE, true);
    private static final ErrorClassification FALLBACK = new ErrorClassification(REQUEST_FAILED, false);

    private TokenHubErrorMapper() {
    }

    public static TextProviderException fromHttpResponse(int httpStatus, String responseBody, String retryAfter) {
        return map(httpStatus, parseError(responseBody), retryAfter);
    }

    public static TextProviderException fromStreamError(JsonNode error) {
        return map(null, error, null);
    }

    private static TextProviderException map(Integer httpStatus, JsonNode error, String retryAfter) {
        String code = safeField(field(error, "code"), MAX_CODE_LENGTH);
        String requestId = safeField(field(error, "request_id"), MAX_REQUEST_ID_LENGTH);
        if (requestId == null) {
            requestId = safeField(field(error, "reqid"), MAX_REQUEST_ID_LENGTH);
        }
        String errorType = safeField(field(error, "type"), MAX_CODE_LENGTH);
        String rawMessage = error != null && error.isString() ? error.stringValue() : field(error, "message");
        String safeMessage = safeMessage(rawMessage);
        ErrorClassification classification = classify(httpStatus, code, errorType);
        Long retryAfterSeconds = parseRetryAfter(retryAfter);
        StringBuilder message = new StringBuilder("TokenHub request failed");
        List<String> details = new ArrayList<>();
        if (httpStatus != null) {
            details.add("HTTP " + httpStatus);
        }
        if (code != null) {
            details.add("code " + code);
        }
        if (requestId != null) {
            details.add("request_id " + requestId);
        }
        if (!details.isEmpty()) {
            message.append(" (").append(String.join(", ", details)).append(')');
        }
        if (safeMessage != null) {
            message.append(": ").append(safeMessage);
        }
        if (classification.retryable() && retryAfterSeconds != null) {
            if (message.charAt(message.length() - 1) != '.') {
                message.append('.');
            }
            message.append(" Retry-After: ").append(retryAfterSeconds).append('s');
        }
        if (message.charAt(message.length() - 1) != '.') {
            message.append('.');
        }
        return new TextProviderException(
                classification.code(),
                message.toString(),
                null,
                classification.retryable(),
                retryAfterSeconds == null ? null : Duration.ofSeconds(retryAfterSeconds));
    }

    private static ErrorClassification classify(Integer httpStatus, String code, String errorType) {
        Integer numericCode = numericCode(code);
        if (numericCode != null) {
            if (numericCode == 401007 || numericCode == 401008 || numericCode == 403004) {
                return BALANCE;
            }
            if (numericCode == 400004 || numericCode == 401006 || numericCode == 400005) {
                return MODEL;
            }
        }
        if (code != null) {
            if (code.startsWith("402")) {
                return BALANCE;
            }
            if (code.startsWith("451")) {
                return FILTERED;
            }
            if (code.startsWith("429")) {
                return RATE_LIMIT;
            }
            if (code.startsWith("401")) {
                return AUTH;
            }
            if (code.startsWith("403")) {
                return PERMISSION;
            }
            if (code.startsWith("400")) {
                return INVALID;
            }
            if (code.startsWith("5")) {
                return UPSTREAM;
            }
        }
        ErrorClassification byType = classifyType(errorType);
        if (byType != null) {
            return byType;
        }
        if (httpStatus != null) {
            if (httpStatus == 402) {
                return BALANCE;
            }
            if (httpStatus == 451) {
                return FILTERED;
            }
            if (httpStatus == 429) {
                return RATE_LIMIT;
            }
            if (httpStatus == 401) {
                return AUTH;
            }
            if (httpStatus == 403) {
                return PERMISSION;
            }
            if (httpStatus == 400 || httpStatus == 413) {
                return INVALID;
            }
            if (httpStatus == 404 || httpStatus == 410) {
                return MODEL;
            }
            if (httpStatus >= 500) {
                return UPSTREAM;
            }
        }
        return FALLBACK;
    }

    private static ErrorClassification classifyType(String errorType) {
        if (errorType == null) {
            return null;
        }
        return switch (errorType) {
            case "authentication_error" -> AUTH;
            case "permission_error" -> PERMISSION;
            case "billing_error" -> BALANCE;
            case "not_found_error" -> MODEL;
            case "invalid_request_error", "request_too_large" -> INVALID;
            case "rate_limit_error" -> RATE_LIMIT;
            case "overloaded_error", "api_error", "server_error", "timeout_error" -> UPSTREAM;
            default -> null;
        };
    }

    private static JsonNode parseError(String responseBody) {
        if (!StringUtils.hasText(responseBody)) {
            return null;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(responseBody);
            if (root == null || !root.isObject()) {
                return null;
            }
            JsonNode error = root.get("error");
            if (error != null && !error.isNull()) {
                return error;
            }
            return root.has("code") || root.has("message") ? root : null;
        } catch (JacksonException exception) {
            return null;
        }
    }

    private static String field(JsonNode node, String name) {
        if (node == null || !node.isObject()) {
            return null;
        }
        JsonNode value = node.get(name);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isString() || value.isNumber()) {
            return value.asString();
        }
        return null;
    }

    private static String safeField(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
        if (normalized.isEmpty()) {
            return null;
        }
        return normalized.length() > maxLength ? normalized.substring(0, maxLength) : normalized;
    }

    private static String safeMessage(String rawMessage) {
        if (!StringUtils.hasText(rawMessage)) {
            return null;
        }
        String normalized = rawMessage.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) <= MAX_ERROR_MESSAGE_LENGTH) {
            return normalized;
        }
        int end = normalized.offsetByCodePoints(0, MAX_ERROR_MESSAGE_LENGTH - 3);
        return normalized.substring(0, end) + "...";
    }

    private static Integer numericCode(String code) {
        if (code == null || code.isEmpty() || code.length() > 9) {
            return null;
        }
        for (int index = 0; index < code.length(); index++) {
            if (!Character.isDigit(code.charAt(index))) {
                return null;
            }
        }
        try {
            return Integer.parseInt(code);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static Long parseRetryAfter(String retryAfter) {
        if (!StringUtils.hasText(retryAfter)) {
            return null;
        }
        String trimmed = retryAfter.trim();
        if (trimmed.isEmpty() || trimmed.length() > 18) {
            return null;
        }
        for (int index = 0; index < trimmed.length(); index++) {
            if (!Character.isDigit(trimmed.charAt(index))) {
                return null;
            }
        }
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private record ErrorClassification(String code, boolean retryable) {
    }
}
