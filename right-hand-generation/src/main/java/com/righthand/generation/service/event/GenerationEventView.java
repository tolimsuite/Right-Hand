package com.righthand.generation.service.event;

import java.time.Instant;

public record GenerationEventView(long seq, String eventType, Instant createdAt) {
}
