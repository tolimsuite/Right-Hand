package com.righthand.realtime.service.presence;

import java.time.Instant;

public record RealtimePresenceConnection(
        String connectionId,
        String channel,
        String instanceId,
        Instant connectedAt,
        Instant lastHeartbeatAt,
        Instant expiresAt) {
    public RealtimePresenceConnection {
        if (connectionId == null || connectionId.isBlank()) {
            throw new IllegalArgumentException("connectionId must not be blank");
        }
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        if (instanceId == null || instanceId.isBlank()) {
            throw new IllegalArgumentException("instanceId must not be blank");
        }
        if (connectedAt == null || lastHeartbeatAt == null || expiresAt == null) {
            throw new IllegalArgumentException("presence timestamps must not be null");
        }
    }
}
