package com.righthand.assistant.service.run;

import com.righthand.assistant.service.session.AssistantMessageView;
import java.math.BigDecimal;
import java.time.Instant;

public record AssistantRunView(
        long id,
        long sessionId,
        long ownerUserId,
        String modelCode,
        String status,
        String billingStatus,
        BigDecimal unitCost,
        BigDecimal actualCost,
        String errorCode,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt,
        AssistantMessageView userMessage,
        AssistantMessageView assistantMessage) {
}
