package com.righthand.assistant.service.stream;

import java.time.Instant;

public record AssistantStreamDeltaView(long id, long runId, long seq, String delta, Instant createdAt) {
}
