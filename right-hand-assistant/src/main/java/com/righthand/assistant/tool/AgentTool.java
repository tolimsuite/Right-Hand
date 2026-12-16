package com.righthand.assistant.tool;

import tools.jackson.databind.JsonNode;

public interface AgentTool {
    String name();

    String description();

    boolean requiresApproval();

    void validate(JsonNode arguments);

    JsonNode execute(AgentToolContext context, JsonNode arguments);
}
