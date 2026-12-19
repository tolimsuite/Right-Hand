package cn.tolim.righthand.application.core.billing.admission;

public record ReservationIdentity(
        Long reservationId,
        Long authorizationId,
        Long authorizationRevision,
        Long runtimeRunId,
        Long runtimeStepId,
        String stableStepKey,
        Long approvalId,
        Integer attemptNo,
        String operationKind,
        String logicalCallKey) {}
