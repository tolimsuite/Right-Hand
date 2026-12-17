package com.righthand.compute.service.node;

import com.righthand.compute.domain.ComputeNodeHealthStatus;
import com.righthand.compute.domain.ComputeNodeState;
import java.time.Instant;
import java.util.List;

public record ComputeNodeView(
        long id,
        String name,
        String description,
        String endpoint,
        String poolCode,
        ComputeNodeState state,
        ComputeNodeHealthStatus healthStatus,
        Instant healthCheckedAt,
        String workerId,
        String securityMode,
        List<String> engines,
        List<String> taskKinds,
        int maxConcurrency,
        long cpuMillis,
        long memoryBytes,
        long scratchBytes,
        Instant probeValidUntil,
        long createdByUserId,
        long updatedByUserId,
        Instant createdAt,
        Instant updatedAt,
        Instant deactivatedAt) {
    public ComputeNodeView {
        engines = List.copyOf(engines);
        taskKinds = List.copyOf(taskKinds);
    }
}
