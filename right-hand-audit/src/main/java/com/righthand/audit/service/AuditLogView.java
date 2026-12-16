package com.righthand.audit.service;

import com.righthand.audit.domain.AuditOutcome;
import java.time.Instant;

public record AuditLogView(
        long id,
        String traceId,
        Long actorUserId,
        String httpMethod,
        String path,
        String action,
        int statusCode,
        AuditOutcome outcome,
        long durationMs,
        Instant occurredAt) {
}