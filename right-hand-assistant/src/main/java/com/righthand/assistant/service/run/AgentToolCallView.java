package com.righthand.assistant.service.run;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

public record AgentToolCallView(
        long id,
        long runId,
        long sessionId,
        long ownerUserId,
        int iteration,
        String toolName,
        JsonNode arguments,
        String status,
        boolean requiresApproval,
        JsonNode result,
        String errorCode,
        String errorMessage,
        Long decidedByUserId,
        Instant decidedAt,
        Instant createdAt,
        Instant updatedAt) {
}
