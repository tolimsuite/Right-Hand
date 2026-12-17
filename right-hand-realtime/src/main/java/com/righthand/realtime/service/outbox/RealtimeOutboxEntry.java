package com.righthand.realtime.service.outbox;

import com.righthand.realtime.service.hub.RealtimeSignal;

public record RealtimeOutboxEntry(long id, RealtimeSignal signal) {
    public RealtimeOutboxEntry {
        if (id < 1) {
            throw new IllegalArgumentException("id must be positive: " + id);
        }
        if (signal == null) {
            throw new IllegalArgumentException("signal must not be null");
        }
    }
}
