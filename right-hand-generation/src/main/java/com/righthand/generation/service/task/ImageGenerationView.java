package com.righthand.generation.service.task;

import java.math.BigDecimal;
import java.time.Instant;

public record ImageGenerationView(
        long id,
        long ownerUserId,
        String modelCode,
        String prompt,
        String size,
        String status,
        String billingStatus,
        BigDecimal unitCost,
        BigDecimal frozenAmount,
        BigDecimal actualCost,
        Long resultAssetId,
        String resultUrl,
        String errorCode,
        String errorMessage,
        int attemptCount,
        Instant createdAt,
        Instant updatedAt,
        Long workspaceId,
        String nodeId) {
}
