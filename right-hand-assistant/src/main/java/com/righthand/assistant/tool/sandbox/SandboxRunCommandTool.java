package com.righthand.assistant.tool.sandbox;

import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolContext;
import com.righthand.assistant.tool.ToolArguments;
import com.righthand.sandbox.configuration.SandboxSettings;
import com.righthand.sandbox.service.SandboxExecutionView;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(prefix = "right-hand.sandbox", name = "enabled", havingValue = "true")
public class SandboxRunCommandTool implements AgentTool {
    private final SandboxService sandboxService;
    private final SandboxSettings sandboxSettings;
    private final ObjectMapper objectMapper;

    public SandboxRunCommandTool(
            SandboxService sandboxService, SandboxSettings sandboxSettings, ObjectMapper objectMapper) {
        this.sandboxService = sandboxService;
        this.sandboxSettings = sandboxSettings;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "sandbox_run_command";
    }

    @Override
    public String description() {
        return "Run a shell command in the assistant run's persistent Tencent Cloud sandbox. arguments: "
                + "{\"command\": string (required, non-blank, at most "
                + sandboxSettings.maxCommandLength() + " characters)}. "
                + "Returns JSON with status, stdout, stderr, exitCode, timedOut and error. "
                + "The sandbox is isolated and does not require user approval.";
    }

    @Override
    public boolean requiresApproval() {
        return false;
    }

    @Override
    public void validate(JsonNode arguments) {
        ToolArguments.requireObject(arguments);
        ToolArguments.requiredText(arguments, "command", sandboxSettings.maxCommandLength());
    }

    @Override
    public JsonNode execute(AgentToolContext context, JsonNode arguments) {
        String command = ToolArguments.requiredText(
                arguments, "command", sandboxSettings.maxCommandLength());
        SandboxSessionView session =
                sandboxService.findOrCreateAssistantSession(context.ownerUserId(), context.runId());
        SandboxExecutionView execution = sandboxService.executeCommand(
                session.id(), context.ownerUserId(), false, command);
        return SandboxToolSupport.executionResult(objectMapper, execution);
    }
}
