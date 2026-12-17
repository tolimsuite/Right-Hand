package com.righthand.assistant.tool.image;

import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolContext;
import com.righthand.assistant.tool.ToolArguments;
import com.righthand.generation.service.task.ImageGenerationService;
import com.righthand.generation.service.task.ImageGenerationView;
import com.righthand.generation.service.task.SubmitImageGenerationCommand;
import com.righthand.identity.domain.LocalPrincipal;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class GenerateImageTool implements AgentTool {
    private static final int MAX_MODEL_CODE_LENGTH = 128;
    private static final int MAX_PROMPT_LENGTH = 4000;
    private static final int MAX_SIZE_LENGTH = 32;
    private static final int MAX_NODE_ID_LENGTH = 128;

    private final ImageGenerationService imageGenerationService;
    private final ObjectMapper objectMapper;

    public GenerateImageTool(ImageGenerationService imageGenerationService, ObjectMapper objectMapper) {
        this.imageGenerationService = imageGenerationService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "generate_image";
    }

    @Override
    public String description() {
        return "Submit an image generation task. arguments: {\"modelCode\": string, \"prompt\": string, "
                + "\"size\": string, optional \"workspaceId\": positive integer and \"nodeId\": string "
                + "which must be provided together}.";
    }

    @Override
    public boolean requiresApproval() {
        return true;
    }

    @Override
    public void validate(JsonNode arguments) {
        ToolArguments.requireObject(arguments);
        ToolArguments.requiredText(arguments, "modelCode", MAX_MODEL_CODE_LENGTH);
        ToolArguments.requiredText(arguments, "prompt", MAX_PROMPT_LENGTH);
        ToolArguments.requiredText(arguments, "size", MAX_SIZE_LENGTH);
        Long workspaceId = ToolArguments.optionalPositiveLong(arguments, "workspaceId");
        String nodeId = ToolArguments.optionalText(arguments, "nodeId", MAX_NODE_ID_LENGTH);
        if ((workspaceId == null) != (nodeId == null)) {
            throw ToolArguments.invalid("workspaceId and nodeId must be provided together.");
        }
    }

    @Override
    public JsonNode execute(AgentToolContext context, JsonNode arguments) {
        String modelCode = ToolArguments.requiredText(arguments, "modelCode", MAX_MODEL_CODE_LENGTH).trim();
        String prompt = ToolArguments.requiredText(arguments, "prompt", MAX_PROMPT_LENGTH);
        String size = ToolArguments.requiredText(arguments, "size", MAX_SIZE_LENGTH).trim();
        Long workspaceId = ToolArguments.optionalPositiveLong(arguments, "workspaceId");
        String nodeId = ToolArguments.optionalText(arguments, "nodeId", MAX_NODE_ID_LENGTH);
        if (nodeId != null) {
            nodeId = nodeId.trim();
        }
        SubmitImageGenerationCommand command = new SubmitImageGenerationCommand(
                modelCode,
                prompt,
                size,
                "assistant-tool-call-" + context.toolCallId(),
                workspaceId,
                nodeId);
        ImageGenerationView task = imageGenerationService.submit(command, ownerPrincipal(context.ownerUserId()));
        ObjectNode result = objectMapper.createObjectNode();
        result.put("taskId", task.id());
        result.put("status", task.status());
        result.put("modelCode", task.modelCode());
        result.put("size", task.size());
        return result;
    }

    private static LocalPrincipal ownerPrincipal(long ownerUserId) {
        return new LocalPrincipal(
                ownerUserId,
                "assistant-agent",
                "assistant-agent-" + ownerUserId,
                null,
                null,
                Set.of("USER"),
                Set.of());
    }
}
