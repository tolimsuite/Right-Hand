package com.righthand.assistant.tool.sandbox;

import com.righthand.assistant.tool.ToolArguments;
import com.righthand.sandbox.service.SandboxExecutionView;
import java.nio.charset.StandardCharsets;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

final class SandboxToolSupport {
    static final int MAX_LANGUAGE_LENGTH = 64;
    static final int MAX_PATH_LENGTH = 1024;

    private SandboxToolSupport() {
    }

    static String requiredContent(JsonNode arguments, int maxBytes) {
        JsonNode node = arguments.get("content");
        if (node == null || !node.isString()) {
            throw ToolArguments.invalid("content is required and must be a string.");
        }
        String content = node.stringValue();
        if (content.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            throw ToolArguments.invalid("content must not exceed " + maxBytes + " UTF-8 bytes.");
        }
        return content;
    }

    static ObjectNode executionResult(ObjectMapper objectMapper, SandboxExecutionView execution) {
        ObjectNode result = objectMapper.createObjectNode();
        result.put("executionId", execution.id());
        result.put("sessionId", execution.sessionId());
        result.put("status", execution.status().name());
        result.put("stdout", execution.stdout());
        result.put("stderr", execution.stderr());
        ArrayNode results = result.putArray("results");
        for (JsonNode item : execution.results()) {
            results.add(item);
        }
        if (execution.error() == null) {
            result.putNull("error");
        } else {
            result.set("error", execution.error());
        }
        if (execution.exitCode() == null) {
            result.putNull("exitCode");
        } else {
            result.put("exitCode", execution.exitCode());
        }
        result.put("timedOut", execution.timedOut());
        if (execution.executionCount() == null) {
            result.putNull("executionCount");
        } else {
            result.put("executionCount", execution.executionCount());
        }
        result.put("durationMs", execution.durationMs());
        result.put("stdoutTruncated", execution.stdoutTruncated());
        result.put("stderrTruncated", execution.stderrTruncated());
        return result;
    }
}
