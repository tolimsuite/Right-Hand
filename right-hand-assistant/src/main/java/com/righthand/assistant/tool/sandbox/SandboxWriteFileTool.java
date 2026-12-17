package com.righthand.assistant.tool.sandbox;

import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolContext;
import com.righthand.assistant.tool.ToolArguments;
import com.righthand.sandbox.configuration.SandboxSettings;
import com.righthand.sandbox.service.SandboxFileWriteResult;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
@ConditionalOnProperty(prefix = "right-hand.sandbox", name = "enabled", havingValue = "true")
public class SandboxWriteFileTool implements AgentTool {
    private final SandboxService sandboxService;
    private final SandboxSettings sandboxSettings;
    private final ObjectMapper objectMapper;

    public SandboxWriteFileTool(
            SandboxService sandboxService, SandboxSettings sandboxSettings, ObjectMapper objectMapper) {
        this.sandboxService = sandboxService;
        this.sandboxSettings = sandboxSettings;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "sandbox_write_file";
    }

    @Override
    public String description() {
        return "Write a UTF-8 text file in the assistant run's persistent Tencent Cloud sandbox. arguments: "
                + "{\"path\": string (required, at most " + SandboxToolSupport.MAX_PATH_LENGTH
                + " characters), \"content\": string (required, at most "
                + sandboxSettings.maxFileBytes() + " UTF-8 bytes)}. "
                + "Returns JSON with path and bytesWritten. "
                + "The sandbox is isolated and does not require user approval.";
    }

    @Override
    public boolean requiresApproval() {
        return false;
    }

    @Override
    public void validate(JsonNode arguments) {
        ToolArguments.requireObject(arguments);
        ToolArguments.requiredText(arguments, "path", SandboxToolSupport.MAX_PATH_LENGTH);
        SandboxToolSupport.requiredContent(arguments, sandboxSettings.maxFileBytes());
    }

    @Override
    public JsonNode execute(AgentToolContext context, JsonNode arguments) {
        String path = ToolArguments.requiredText(arguments, "path", SandboxToolSupport.MAX_PATH_LENGTH);
        String content = SandboxToolSupport.requiredContent(arguments, sandboxSettings.maxFileBytes());
        SandboxSessionView session =
                sandboxService.findOrCreateAssistantSession(context.ownerUserId(), context.runId());
        SandboxFileWriteResult result = sandboxService.writeFile(
                session.id(), context.ownerUserId(), false, path, content);
        ObjectNode response = objectMapper.createObjectNode();
        response.put("path", result.path());
        response.put("bytesWritten", result.bytesWritten());
        return response;
    }
}
