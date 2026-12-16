package com.righthand.communal.event;

import java.time.Instant;

public record ImageGenerationFailedEvent(
        long taskId,
        long ownerUserId,
        String errorCode,
        String errorMessage,
        Instant occurredAt) {
    public ImageGenerationFailedEvent {
        if (errorCode == null || errorCode.isBlank()) {
            throw new IllegalArgumentException("errorCode must not be blank.");
        }
        if (errorMessage != null && errorMessage.length() > 500) {
            throw new IllegalArgumentException("errorMessage must not exceed 500 characters.");
        }
        if (occurredAt == null) {
            throw new IllegalArgumentException("occurredAt is required.");
        }
    }
}
