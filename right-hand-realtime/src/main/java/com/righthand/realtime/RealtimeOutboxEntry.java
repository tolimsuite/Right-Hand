package com.righthand.realtime;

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
