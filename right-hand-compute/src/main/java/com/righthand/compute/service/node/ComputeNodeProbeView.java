package com.righthand.compute.service.node;

import java.time.Instant;
import java.util.List;

public record ComputeNodeProbeView(
        long id,
        long nodeId,
        String workerId,
        String securityMode,
        List<String> engines,
        List<String> taskKinds,
        long cpuMillis,
        long memoryBytes,
        long scratchBytes,
        int maxConcurrency,
        int activeJobs,
        String message,
        Instant checkedAt,
        long checkedByUserId,
        Instant expiresAt) {
    public ComputeNodeProbeView {
        engines = List.copyOf(engines);
        taskKinds = List.copyOf(taskKinds);
    }
}
