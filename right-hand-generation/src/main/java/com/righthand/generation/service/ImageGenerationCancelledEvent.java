package com.righthand.generation.service;

import java.time.Instant;

public record ImageGenerationCancelledEvent(
        long taskId,
        long ownerUserId,
        String errorCode,
        String errorMessage,
        Instant occurredAt) {
    public ImageGenerationCancelledEvent {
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
