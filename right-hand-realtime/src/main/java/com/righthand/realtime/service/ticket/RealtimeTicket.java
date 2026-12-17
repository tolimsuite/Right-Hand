package com.righthand.realtime.service.ticket;

import java.time.Instant;

public record RealtimeTicket(String ticket, String channel, Instant expiresAt) {
    public RealtimeTicket {
        if (ticket == null || ticket.isBlank()) {
            throw new IllegalArgumentException("ticket must not be blank");
        }
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        if (expiresAt == null) {
            throw new IllegalArgumentException("expiresAt must not be null");
        }
    }
}
