package com.righthand.studio.service.event;

import java.time.Instant;

public record StudioGenerationJobEventView(
        long seq,
        String eventType,
        String jobStatus,
        String dataJson,
        Instant createdAt) {
}
