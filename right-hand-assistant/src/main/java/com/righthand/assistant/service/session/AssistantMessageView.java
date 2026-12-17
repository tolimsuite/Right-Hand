package com.righthand.assistant.service.session;

import java.time.Instant;

public record AssistantMessageView(
        long id,
        long sessionId,
        long ownerUserId,
        long seq,
        String role,
        String content,
        String clientRequestId,
        Instant createdAt) {
}
