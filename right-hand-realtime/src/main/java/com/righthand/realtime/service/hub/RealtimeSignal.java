package com.righthand.realtime.service.hub;

public record RealtimeSignal(String channel, long seq) {
    public RealtimeSignal {
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        if (seq < 1) {
            throw new IllegalArgumentException("seq must be positive: " + seq);
        }
    }
}
