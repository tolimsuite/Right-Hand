package com.righthand.runtime.service;

import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class RuntimeAgentPlanParser {
    private static final int MAX_TOOL_NAME_LENGTH = 64;

    private final ObjectMapper objectMapper;

    RuntimeAgentPlanParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    Plan parse(String raw) {
        if (!StringUtils.hasText(raw)) {
            return new InvalidPlan("response is empty");
        }
        JsonNode root;
        try {
            root = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(stripCodeFence(raw.trim()));
        } catch (JacksonException exception) {
            return new InvalidPlan("response is not valid JSON");
        }
        if (root == null || !root.isObject()) {
            return new InvalidPlan("response must be a JSON object");
        }
        JsonNode typeNode = root.get("type");
        if (typeNode == null || !typeNode.isString()) {
            return new InvalidPlan("type must be tool or final");
        }
        return switch (typeNode.stringValue()) {
            case "final" -> parseFinal(root);
            case "tool" -> parseTool(root);
            default -> new InvalidPlan("type must be tool or final");
        };
    }

    private Plan parseFinal(JsonNode root) {
        JsonNode contentNode = root.get("content");
        if (contentNode == null || !contentNode.isString()) {
            return new InvalidPlan("final content must be a string");
        }
        return new FinalAnswer(contentNode.stringValue());
    }

    private Plan parseTool(JsonNode root) {
        JsonNode toolNode = root.get("tool");
        if (toolNode == null || !toolNode.isString() || !StringUtils.hasText(toolNode.stringValue())) {
            return new InvalidPlan("tool must be a non-blank string");
        }
        String toolName = toolNode.stringValue().trim();
        if (toolName.length() > MAX_TOOL_NAME_LENGTH) {
            return new InvalidPlan("tool name must not exceed 64 characters");
        }
        JsonNode arguments = root.get("arguments");
        if (arguments == null || arguments.isNull()) {
            arguments = objectMapper.createObjectNode();
        }
        if (!arguments.isObject()) {
            return new InvalidPlan("arguments must be a JSON object");
        }
        return new ToolCall(toolName, arguments);
    }

    private static String stripCodeFence(String text) {
        if (!text.startsWith("```")) {
            return text;
        }
        int newline = text.indexOf('\n');
        if (newline < 0) {
            return text;
        }
        String unfenced = text.substring(newline + 1).trim();
        if (unfenced.endsWith("```")) {
            return unfenced.substring(0, unfenced.length() - 3).trim();
        }
        return unfenced;
    }

    sealed interface Plan permits ToolCall, FinalAnswer, InvalidPlan {
    }

    record ToolCall(String toolName, JsonNode arguments) implements Plan {
    }

    record FinalAnswer(String content) implements Plan {
    }

    record InvalidPlan(String detail) implements Plan {
    }
}
