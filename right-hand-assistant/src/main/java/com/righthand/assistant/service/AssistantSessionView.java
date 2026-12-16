package com.righthand.assistant.service;

import java.time.Instant;

public record AssistantSessionView(
        long id,
        long ownerUserId,
        String title,
        Instant createdAt,
        Instant updatedAt) {
}
