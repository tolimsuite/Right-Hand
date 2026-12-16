package com.righthand.generation.service;

import java.time.Instant;

public record GenerationEventView(long seq, String eventType, Instant createdAt) {
}
