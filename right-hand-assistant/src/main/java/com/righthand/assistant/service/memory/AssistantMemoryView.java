package com.righthand.assistant.service.memory;

import java.time.Instant;

public record AssistantMemoryView(
        long id,
        long ownerUserId,
        String content,
        Long sourceRunId,
        Instant createdAt,
        Instant updatedAt) {
}
