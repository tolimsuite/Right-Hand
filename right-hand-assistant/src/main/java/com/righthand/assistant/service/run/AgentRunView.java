package com.righthand.assistant.service.run;

import com.righthand.assistant.service.session.AssistantMessageView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record AgentRunView(
        long id,
        long sessionId,
        long ownerUserId,
        String modelCode,
        String kind,
        String status,
        String billingStatus,
        BigDecimal unitCost,
        BigDecimal actualCost,
        String errorCode,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt,
        AssistantMessageView userMessage,
        AssistantMessageView assistantMessage,
        JsonNode plan,
        int iterationCount,
        int maxSteps,
        List<AgentToolCallView> toolCalls,
        AgentToolCallView pendingApproval) {
    public AgentRunView {
        toolCalls = List.copyOf(toolCalls);
    }
}
