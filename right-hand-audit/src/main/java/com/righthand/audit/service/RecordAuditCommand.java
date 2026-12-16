package com.righthand.audit.service;

public record RecordAuditCommand(
        String traceId,
        Long actorUserId,
        String httpMethod,
        String path,
        int statusCode,
        long durationMs,
        String action) {
    public RecordAuditCommand(
            String traceId,
            Long actorUserId,
            String httpMethod,
            String path,
            int statusCode,
            long durationMs) {
        this(traceId, actorUserId, httpMethod, path, statusCode, durationMs, null);
    }
}
