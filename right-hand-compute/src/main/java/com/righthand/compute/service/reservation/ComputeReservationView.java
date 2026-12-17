package com.righthand.compute.service.reservation;

import com.righthand.compute.domain.ComputeReservationState;
import java.time.Instant;

public record ComputeReservationView(
        long id,
        String requestKey,
        String taskKey,
        String projectKey,
        String poolCode,
        String engine,
        String taskKind,
        Long nodeId,
        long cpuMillis,
        long memoryBytes,
        long scratchBytes,
        ComputeReservationState state,
        Long queuePosition,
        long createdByUserId,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt,
        Instant cancelledAt) {
}
