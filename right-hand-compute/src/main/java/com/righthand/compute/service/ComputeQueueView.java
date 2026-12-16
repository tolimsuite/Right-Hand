package com.righthand.compute.service;

import java.time.Instant;

public record ComputeQueueView(
        long id,
        long reservationId,
        String requestKey,
        String taskKey,
        String poolCode,
        String engine,
        String taskKind,
        long position,
        Instant createdAt) {
}
