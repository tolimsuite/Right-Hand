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
public class SandboxRunCodeTool implements AgentTool {
    private final SandboxService sandboxService;
    private final SandboxSettings sandboxSettings;
    private final ObjectMapper objectMapper;

    public SandboxRunCodeTool(
            SandboxService sandboxService, SandboxSettings sandboxSettings, ObjectMapper objectMapper) {
        this.sandboxService = sandboxService;
        this.sandboxSettings = sandboxSettings;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "sandbox_run_code";
    }

    @Override
    public String description() {
        return "Run code in the assistant run's persistent Tencent Cloud sandbox. arguments: "
                + "{\"code\": string (required, non-blank, at most " + sandboxSettings.maxCodeLength()
                + " characters), \"language\": string (optional, for example \"python\", at most "
                + SandboxToolSupport.MAX_LANGUAGE_LENGTH + " characters)}. "
                + "Returns JSON with status, stdout, stderr, results, error, executionCount and exitCode. "
                + "The sandbox is isolated and does not require user approval.";
    }

    @Override
    public boolean requiresApproval() {
        return false;
    }

    @Override
    public void validate(JsonNode arguments) {
        ToolArguments.requireObject(arguments);
        ToolArguments.requiredText(arguments, "code", sandboxSettings.maxCodeLength());
        ToolArguments.optionalText(arguments, "language", SandboxToolSupport.MAX_LANGUAGE_LENGTH);
    }

    @Override
    public JsonNode execute(AgentToolContext context, JsonNode arguments) {
        String code = ToolArguments.requiredText(arguments, "code", sandboxSettings.maxCodeLength());
        String language = ToolArguments.optionalText(
                arguments, "language", SandboxToolSupport.MAX_LANGUAGE_LENGTH);
        SandboxSessionView session =
                sandboxService.findOrCreateAssistantSession(context.ownerUserId(), context.runId());
        SandboxExecutionView execution =
                sandboxService.executeCode(session.id(), context.ownerUserId(), false, code, language);
        return SandboxToolSupport.executionResult(objectMapper, execution);
    }
}
