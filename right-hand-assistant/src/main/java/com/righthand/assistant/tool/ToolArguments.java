package com.righthand.assistant.tool;

import com.righthand.support.error.ValidationException;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

public final class ToolArguments {
    public static final String INVALID_CODE = "ASSISTANT_AGENT_INVALID_TOOL_ARGUMENTS";

    private ToolArguments() {
    }

    public static void requireObject(JsonNode arguments) {
        if (arguments == null || !arguments.isObject()) {
            throw invalid("Tool arguments must be a JSON object.");
        }
    }

    public static String requiredText(JsonNode arguments, String field, int maxLength) {
        JsonNode node = arguments.get(field);
        if (node == null || !node.isString() || !StringUtils.hasText(node.stringValue())) {
            throw invalid(field + " is required and must be a non-blank string.");
        }
        String value = node.stringValue();
        if (value.length() > maxLength) {
            throw invalid(field + " must not exceed " + maxLength + " characters.");
        }
        return value;
    }

    public static String optionalText(JsonNode arguments, String field, int maxLength) {
        JsonNode node = arguments.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isString() || !StringUtils.hasText(node.stringValue())) {
            throw invalid(field + " must be a non-blank string when provided.");
        }
        String value = node.stringValue();
        if (value.length() > maxLength) {
            throw invalid(field + " must not exceed " + maxLength + " characters.");
        }
        return value;
    }

    public static Long optionalPositiveLong(JsonNode arguments, String field) {
        JsonNode node = arguments.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() <= 0) {
            throw invalid(field + " must be a positive integer when provided.");
        }
        return node.longValue();
    }

    public static ValidationException invalid(String message) {
        return new ValidationException(INVALID_CODE, message);
    }
}
