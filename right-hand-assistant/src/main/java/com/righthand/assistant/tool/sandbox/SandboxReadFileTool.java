package com.righthand.assistant.tool.sandbox;

import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolContext;
import com.righthand.assistant.tool.ToolArguments;
import com.righthand.sandbox.service.SandboxFileContent;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
@ConditionalOnProperty(prefix = "right-hand.sandbox", name = "enabled", havingValue = "true")
public class SandboxReadFileTool implements AgentTool {
    private final SandboxService sandboxService;
    private final ObjectMapper objectMapper;

    public SandboxReadFileTool(SandboxService sandboxService, ObjectMapper objectMapper) {
        this.sandboxService = sandboxService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "sandbox_read_file";
    }

    @Override
    public String description() {
        return "Read a UTF-8 text file from the assistant run's persistent Tencent Cloud sandbox. arguments: "
                + "{\"path\": string (required, at most " + SandboxToolSupport.MAX_PATH_LENGTH
                + " characters)}. Returns JSON with path and content. "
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
    }

    @Override
    public JsonNode execute(AgentToolContext context, JsonNode arguments) {
        String path = ToolArguments.requiredText(arguments, "path", SandboxToolSupport.MAX_PATH_LENGTH);
        SandboxSessionView session =
                sandboxService.findOrCreateAssistantSession(context.ownerUserId(), context.runId());
        SandboxFileContent file =
                sandboxService.readFile(session.id(), context.ownerUserId(), false, path);
        ObjectNode response = objectMapper.createObjectNode();
        response.put("path", file.path());
        response.put("content", file.content());
        return response;
    }
}
