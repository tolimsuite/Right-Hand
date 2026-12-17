package com.righthand.realtime.service.events;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

public record UserEventView(
        long id,
        long userId,
        long seq,
        String eventType,
        JsonNode payload,
        Instant createdAt,
        Instant readAt) {
}
