package com.righthand.compute.service.node;

import java.util.List;

public record RecordComputeNodeProbeCommand(
        String workerId,
        String securityMode,
        List<String> engines,
        List<String> taskKinds,
        long cpuMillis,
        long memoryBytes,
        long scratchBytes,
        int maxConcurrency,
        int activeJobs,
        String message) {
}
