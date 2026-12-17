package com.righthand.compute.service.node;

import com.righthand.compute.domain.ComputeNodeHealthStatus;
import java.time.Instant;

public record ComputeNodeHealthRecordView(
        long id,
        long nodeId,
        ComputeNodeHealthStatus status,
        String message,
        Instant checkedAt,
        long checkedByUserId) {
}
