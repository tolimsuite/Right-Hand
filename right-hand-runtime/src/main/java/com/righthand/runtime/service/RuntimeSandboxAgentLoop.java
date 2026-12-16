package com.righthand.runtime.service;

import com.righthand.model.service.TextModelSpec;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.runtime.infrastructure.persistence.RuntimeRunEntity;
import com.righthand.sandbox.service.SandboxExecutionView;
import com.righthand.sandbox.service.SandboxFileContent;
import com.righthand.sandbox.service.SandboxFileWriteResult;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import com.righthand.support.error.DomainException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class RuntimeSandboxAgentLoop {
    static final int DEFAULT_MAX_TURNS = 5;
    static final int MAX_LIMIT = 20;
    private static final int DEFAULT_REPAIR_ATTEMPTS = 1;
    private static final String RUN_CODE = "sandbox_run_code";
    private static final String RUN_COMMAND = "sandbox_run_command";
    private static final String WRITE_FILE = "sandbox_write_file";
    private static final String READ_FILE = "sandbox_read_file";
    private static final String TOOL_PROTOCOL = """
            You can use a Tencent Cloud Agent Sandbox through these tools.
            Reply with exactly one JSON object on every turn and nothing else; a Markdown code fence around the JSON is allowed.
            To call a tool: {"type":"tool","tool":"<name>","arguments":{...}}
            To finish: {"type":"final","content":"<final answer>"}
            Tool names and argument schemas:
            - sandbox_run_code: {"code": string, "language": string optional}
            - sandbox_run_command: {"command": string}
            - sandbox_write_file: {"path": string, "content": string}
            - sandbox_read_file: {"path": string}
            After each tool call a user message returns the JSON tool result. Continue until you return a final answer.
            """;

    private final SandboxService sandboxService;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RuntimeAgentPlanParser planParser;

    RuntimeSandboxAgentLoop(SandboxService sandboxService, ObjectMapper objectMapper, Clock clock) {
        this.sandboxService = sandboxService;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.planParser = new RuntimeAgentPlanParser(objectMapper);
    }

    void execute(
            RuntimeRunEntity run,
            RuntimeAgentPayload payload,
            TextModelSpec model,
            TextProviderClient client,
            String apiKey,
            String prompt,
            Map<String, String> input,
            SandboxSessionView session,
            EventRecorder recorder) {
        int maxTurns = limit(payload.maxTurns(), DEFAULT_MAX_TURNS);
        int maxToolCalls = limit(payload.maxToolCalls(), maxTurns);
        int maxRepairAttempts = repairLimit(payload.maxRepairAttempts());
        List<TextProviderMessage> messages = new ArrayList<>();
        messages.add(new TextProviderMessage("system", systemPrompt(payload)));
        messages.add(new TextProviderMessage("user", userText(prompt, input)));
        int turnsUsed = 0;
        int toolCallsUsed = 0;
        int repairsUsed = 0;
        while (true) {
            if (turnsUsed >= maxTurns) {
                fail(run, "RUNTIME_AGENT_MAX_STEPS_EXCEEDED",
                        "Runtime agent exceeded the maximum number of model turns.");
                return;
            }
            TextProviderResult result = client.complete(new TextProviderRequest(
                    model.providerCode(), model.baseUrl(), apiKey, model.modelCode(),
                    List.copyOf(messages)));
            turnsUsed++;
            String reply = result == null ? null : result.content();
            String replyContent = reply == null ? "" : reply;
            RuntimeAgentPlanParser.Plan plan = planParser.parse(reply);
            if (plan instanceof RuntimeAgentPlanParser.InvalidPlan invalid) {
                if (repairsUsed < maxRepairAttempts) {
                    messages.add(new TextProviderMessage("assistant", replyContent));
                    messages.add(new TextProviderMessage("user", repairPrompt(invalid.detail())));
                    repairsUsed++;
                    continue;
                }
                fail(run, "RUNTIME_AGENT_INVALID_PLAN",
                        "Runtime agent returned an invalid plan: " + invalid.detail());
                return;
            }
            if (plan instanceof RuntimeAgentPlanParser.FinalAnswer finalAnswer) {
                String content = finalAnswer.content();
                if (!StringUtils.hasText(content)) {
                    fail(run, "RUNTIME_AGENT_EMPTY_OUTPUT",
                            "Runtime agent returned an empty final answer.");
                    return;
                }
                if (content.length() > RuntimeExecutionService.MAX_OUTPUT_LENGTH) {
                    fail(run, "RUNTIME_AGENT_OUTPUT_TOO_LONG",
                            "Runtime agent final answer exceeds the allowed length.");
                    return;
                }
                run.markSucceeded(content, clock.instant());
                return;
            }
            RuntimeAgentPlanParser.ToolCall toolCall = (RuntimeAgentPlanParser.ToolCall) plan;
            if (toolCallsUsed >= maxToolCalls) {
                fail(run, "RUNTIME_AGENT_MAX_TOOL_CALLS_EXCEEDED",
                        "Runtime agent exceeded the maximum number of tool calls.");
                return;
            }
            toolCallsUsed++;
            recorder.record("tool.called", Map.of("tool", toolCall.toolName()));
            ToolOutcome outcome = executeTool(
                    toolCall.toolName(), toolCall.arguments(), session, run.getOwnerUserId());
            messages.add(new TextProviderMessage("assistant", replyContent));
            messages.add(new TextProviderMessage("user", json(outcome.feedback())));
            recorder.record("tool.result", resultEventPayload(toolCall.toolName(), outcome));
        }
    }

    private ToolOutcome executeTool(
            String toolName, JsonNode arguments, SandboxSessionView session, long ownerUserId) {
        try {
            return switch (toolName) {
                case RUN_CODE -> runCode(toolName, arguments, session, ownerUserId);
                case RUN_COMMAND -> runCommand(toolName, arguments, session, ownerUserId);
                case WRITE_FILE -> writeFile(toolName, arguments, session, ownerUserId);
                case READ_FILE -> readFile(toolName, arguments, session, ownerUserId);
                default -> toolFailure(
                        toolName, "UNKNOWN_TOOL", "Unknown sandbox tool: " + toolName);
            };
        } catch (DomainException exception) {
            String message = StringUtils.hasText(exception.getMessage())
                    ? exception.getMessage() : "Sandbox tool execution failed.";
            return toolFailure(toolName, exception.code(), message);
        }
    }

    private ToolOutcome runCode(
            String toolName, JsonNode arguments, SandboxSessionView session, long ownerUserId) {
        String code = requiredText(arguments, "code");
        if (code == null) {
            return invalidArguments(toolName, "sandbox_run_code requires a non-blank string code.");
        }
        JsonNode languageNode = arguments.get("language");
        String language = null;
        if (languageNode != null && !languageNode.isNull()) {
            if (!languageNode.isString()) {
                return invalidArguments(toolName, "sandbox_run_code language must be a string.");
            }
            language = languageNode.stringValue();
        }
        SandboxExecutionView view =
                sandboxService.executeCode(session.id(), ownerUserId, false, code, language);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("stdout", view.stdout());
        fields.put("stderr", view.stderr());
        fields.put("results", view.results());
        fields.put("error", view.error());
        fields.put("executionCount", view.executionCount());
        fields.put("exitCode", view.exitCode());
        fields.put("timedOut", view.timedOut());
        fields.put("stdoutTruncated", view.stdoutTruncated());
        fields.put("stderrTruncated", view.stderrTruncated());
        fields.put("durationMs", view.durationMs());
        return executionOutcome(toolName, view, fields, view.status().name());
    }

    private ToolOutcome runCommand(
            String toolName, JsonNode arguments, SandboxSessionView session, long ownerUserId) {
        String command = requiredText(arguments, "command");
        if (command == null) {
            return invalidArguments(
                    toolName, "sandbox_run_command requires a non-blank string command.");
        }
        SandboxExecutionView view =
                sandboxService.executeCommand(session.id(), ownerUserId, false, command);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("stdout", view.stdout());
        fields.put("stderr", view.stderr());
        fields.put("exitCode", view.exitCode());
        fields.put("timedOut", view.timedOut());
        fields.put("executionCount", view.executionCount());
        fields.put("error", view.error());
        fields.put("stdoutTruncated", view.stdoutTruncated());
        fields.put("stderrTruncated", view.stderrTruncated());
        fields.put("durationMs", view.durationMs());
        String summary = "exitCode=" + view.exitCode() + ", timedOut=" + view.timedOut();
        return executionOutcome(toolName, view, fields, summary);
    }

    private ToolOutcome writeFile(
            String toolName, JsonNode arguments, SandboxSessionView session, long ownerUserId) {
        String path = requiredText(arguments, "path");
        JsonNode contentNode = arguments.get("content");
        if (path == null || contentNode == null || !contentNode.isString()) {
            return invalidArguments(
                    toolName, "sandbox_write_file requires a non-blank path and string content.");
        }
        SandboxFileWriteResult result = sandboxService.writeFile(
                session.id(), ownerUserId, false, path, contentNode.stringValue());
        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("tool", toolName);
        feedback.put("status", "SUCCEEDED");
        feedback.put("path", result.path());
        feedback.put("bytesWritten", result.bytesWritten());
        return new ToolOutcome("SUCCEEDED", "bytesWritten=" + result.bytesWritten(), feedback);
    }

    private ToolOutcome readFile(
            String toolName, JsonNode arguments, SandboxSessionView session, long ownerUserId) {
        String path = requiredText(arguments, "path");
        if (path == null) {
            return invalidArguments(toolName, "sandbox_read_file requires a non-blank string path.");
        }
        SandboxFileContent file =
                sandboxService.readFile(session.id(), ownerUserId, false, path);
        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("tool", toolName);
        feedback.put("status", "SUCCEEDED");
        feedback.put("path", file.path());
        feedback.put("content", file.content());
        int contentLength = file.content() == null ? 0 : file.content().length();
        return new ToolOutcome("SUCCEEDED", "contentLength=" + contentLength, feedback);
    }

    private static ToolOutcome executionOutcome(
            String toolName, SandboxExecutionView view, Map<String, Object> fields, String summary) {
        String status = view.status().name();
        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("tool", toolName);
        feedback.put("status", status);
        feedback.putAll(fields);
        return new ToolOutcome(status, summary, feedback);
    }

    private static ToolOutcome invalidArguments(String toolName, String message) {
        return toolFailure(toolName, "INVALID_TOOL_ARGUMENTS", message);
    }

    private static ToolOutcome toolFailure(String toolName, String errorCode, String message) {
        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("tool", toolName);
        feedback.put("status", "FAILED");
        feedback.put("errorCode", errorCode);
        feedback.put("errorMessage", message);
        return new ToolOutcome("FAILED", errorCode, feedback);
    }

    private static Map<String, Object> resultEventPayload(String toolName, ToolOutcome outcome) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tool", toolName);
        payload.put("status", outcome.status());
        payload.put("summary", outcome.summary());
        return payload;
    }

    private String systemPrompt(RuntimeAgentPayload payload) {
        String basePrompt = payload.systemPrompt() == null ? "" : payload.systemPrompt().strip();
        return StringUtils.hasText(basePrompt)
                ? basePrompt + "\n\n" + TOOL_PROTOCOL.strip()
                : TOOL_PROTOCOL.strip();
    }

    private static String userText(String prompt, Map<String, String> input) {
        StringBuilder userText = new StringBuilder(prompt == null ? "" : prompt);
        if (!input.isEmpty()) {
            if (!userText.isEmpty()) {
                userText.append("\n\n");
            }
            userText.append("Provided inputs:\n");
            for (Map.Entry<String, String> entry : input.entrySet()) {
                userText.append("- ").append(entry.getKey()).append(": ")
                        .append(entry.getValue()).append('\n');
            }
        }
        return userText.toString();
    }

    private static String repairPrompt(String detail) {
        return "Your previous response is invalid: " + detail
                + ". Reply with exactly one JSON object: either "
                + "{\"type\":\"tool\",\"tool\":\"<name>\",\"arguments\":{...}} or "
                + "{\"type\":\"final\",\"content\":\"<final answer>\"}.";
    }

    private static String requiredText(JsonNode arguments, String field) {
        JsonNode node = arguments.get(field);
        if (node == null || !node.isString() || !StringUtils.hasText(node.stringValue())) {
            return null;
        }
        return node.stringValue();
    }

    private static int limit(Integer configured, int defaultValue) {
        int value = configured == null || configured <= 0 ? defaultValue : configured;
        return Math.min(value, MAX_LIMIT);
    }

    private static int repairLimit(Integer configured) {
        if (configured == null || configured <= 0) {
            return DEFAULT_REPAIR_ATTEMPTS;
        }
        return Math.min(configured, MAX_LIMIT);
    }

    private void fail(RuntimeRunEntity run, String errorCode, String errorMessage) {
        run.markFailed(errorCode, errorMessage, clock.instant());
    }

    private String json(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Sandbox tool feedback could not be serialized.", exception);
        }
    }

    @FunctionalInterface
    interface EventRecorder {
        void record(String eventType, Map<String, Object> payload);
    }

    private record ToolOutcome(String status, String summary, Map<String, Object> feedback) {
    }
}
