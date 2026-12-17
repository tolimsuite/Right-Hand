package com.righthand.compute.service.node;

import java.util.List;

public record SaveComputeNodeCommand(
        String name,
        String description,
        String endpoint,
        String poolCode,
        List<String> engines,
        List<String> taskKinds,
        int maxConcurrency,
        long cpuMillis,
        long memoryBytes,
        long scratchBytes) {
}
