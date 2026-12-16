package com.righthand.compute.service;

public record CreateComputeReservationCommand(
        String requestKey,
        String taskKey,
        String projectKey,
        String poolCode,
        String engine,
        String taskKind,
        long cpuMillis,
        long memoryBytes,
        long scratchBytes) {
}
