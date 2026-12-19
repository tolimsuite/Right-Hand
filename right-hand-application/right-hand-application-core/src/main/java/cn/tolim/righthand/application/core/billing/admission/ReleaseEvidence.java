package cn.tolim.righthand.application.core.billing.admission;

public record ReleaseEvidence(
        Long payerUserId,
        Long runtimeRunId,
        Long runtimeStepId,
        String stableStepKey,
        Long approvalId,
        Integer attemptNo,
        String operationKind,
        String logicalCallKey,
        String bizTaskType,
        Long bizTaskId) {}
