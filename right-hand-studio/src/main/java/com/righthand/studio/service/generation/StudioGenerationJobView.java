package com.righthand.studio.service.generation;

import java.math.BigDecimal;
import java.time.Instant;

public record StudioGenerationJobView(
        long id,
        long episodeId,
        String stage,
        String artifactType,
        String modelCode,
        String clientRequestId,
        String input,
        String size,
        Long workspaceId,
        String nodeId,
        String status,
        String billingStatus,
        int attemptNumber,
        Long appliedStageRevision,
        BigDecimal unitCost,
        BigDecimal actualCost,
        Long generationTaskId,
        Long resultAssetId,
        String resultText,
        String resultJson,
        String errorCode,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt) {
}
