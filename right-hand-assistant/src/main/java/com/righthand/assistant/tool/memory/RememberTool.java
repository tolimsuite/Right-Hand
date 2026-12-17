package com.righthand.assistant.tool.memory;

import com.righthand.assistant.entity.memory.AssistantMemoryEntity;
import com.righthand.assistant.repository.memory.AssistantMemoryRepository;
import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolContext;
import com.righthand.assistant.tool.ToolArguments;
import java.time.Clock;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class RememberTool implements AgentTool {
    private static final int MAX_CONTENT_LENGTH = 2000;

    private final AssistantMemoryRepository memoryRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RememberTool(
            AssistantMemoryRepository memoryRepository, ObjectMapper objectMapper, Clock clock) {
        this.memoryRepository = memoryRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "remember";
    }

    @Override
    public String description() {
        return "Save a durable memory for the user. arguments: {\"content\": string with 1 to 2000 characters}.";
    }

    @Override
    public boolean requiresApproval() {
        return false;
    }

    @Override
    public void validate(JsonNode arguments) {
        ToolArguments.requireObject(arguments);
        ToolArguments.requiredText(arguments, "content", MAX_CONTENT_LENGTH);
    }

    @Override
    public JsonNode execute(AgentToolContext context, JsonNode arguments) {
        String content = ToolArguments.requiredText(arguments, "content", MAX_CONTENT_LENGTH);
        AssistantMemoryEntity memory = memoryRepository.save(new AssistantMemoryEntity(
                context.ownerUserId(), content, context.runId(), clock.instant()));
        ObjectNode result = objectMapper.createObjectNode();
        result.put("memoryId", memory.getId());
        result.put("content", content);
        return result;
    }
}
