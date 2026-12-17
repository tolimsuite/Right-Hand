package com.righthand.assistant.service.run;

import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

final class AgentPlanParser {
    private static final int MAX_PLAN_STEPS = 20;
    private static final int MAX_PLAN_ITEM_LENGTH = 500;
    private static final int MAX_TOOL_NAME_LENGTH = 64;
    private static final int MAX_FINAL_CONTENT_LENGTH = 100_000;

    private final ObjectMapper objectMapper;

    AgentPlanParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    PlanParse parse(String raw) {
        if (raw == null || !StringUtils.hasText(raw)) {
            return new InvalidPlan("response is empty");
        }
        String text = stripCodeFence(raw.trim());
        JsonNode root;
        try {
            root = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(text);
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
        String type = typeNode.stringValue();
        ArrayNode plan = objectMapper.createArrayNode();
        JsonNode planNode = root.get("plan");
        if (planNode != null && !planNode.isNull()) {
            if (!planNode.isArray()) {
                return new InvalidPlan("plan must be an array of strings");
            }
            if (planNode.size() > MAX_PLAN_STEPS) {
                return new InvalidPlan("plan must not exceed 20 steps");
            }
            for (JsonNode item : planNode) {
                if (!item.isString() || item.stringValue().length() > MAX_PLAN_ITEM_LENGTH) {
                    return new InvalidPlan("plan must contain strings of at most 500 characters");
                }
                plan.add(item.stringValue());
            }
        }
        ObjectNode normalized = objectMapper.createObjectNode();
        normalized.set("plan", plan);
        normalized.put("type", type);
        if ("final".equals(type)) {
            return parseFinal(root, normalized);
        }
        if ("tool".equals(type)) {
            return parseTool(root, normalized);
        }
        return new InvalidPlan("type must be tool or final");
    }

    private PlanParse parseFinal(JsonNode root, ObjectNode normalized) {
        JsonNode contentNode = root.get("content");
        if (contentNode == null || !contentNode.isString()) {
            return new InvalidPlan("final content must be a string");
        }
        String content = contentNode.stringValue();
        if (!StringUtils.hasText(content) || content.length() > MAX_FINAL_CONTENT_LENGTH) {
            return new InvalidPlan("final content must be between 1 and 100000 characters");
        }
        normalized.put("content", content);
        return new ParsedPlan("final", null, null, null, content, serialize(normalized));
    }

    private PlanParse parseTool(JsonNode root, ObjectNode normalized) {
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
        normalized.put("tool", toolName);
        normalized.set("arguments", arguments);
        return new ParsedPlan(
                "tool", toolName, arguments, serialize(arguments), null, serialize(normalized));
    }

    private String serialize(JsonNode normalized) {
        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Agent plan could not be serialized.", exception);
        }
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

    sealed interface PlanParse permits ParsedPlan, InvalidPlan {
    }

    record ParsedPlan(
            String type,
            String toolName,
            JsonNode arguments,
            String argumentsJson,
            String content,
            String json) implements PlanParse {
    }

    record InvalidPlan(String detail) implements PlanParse {
    }
}
