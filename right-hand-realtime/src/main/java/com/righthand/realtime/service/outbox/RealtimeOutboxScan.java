package com.righthand.realtime.service.outbox;

import java.util.List;

public record RealtimeOutboxScan(
        List<RealtimeOutboxEntry> remoteEntries, long highestScannedId, int scannedCount) {
    public RealtimeOutboxScan {
        remoteEntries = List.copyOf(remoteEntries);
        if (highestScannedId < 0) {
            throw new IllegalArgumentException("highestScannedId must not be negative: " + highestScannedId);
        }
        if (scannedCount < 0) {
            throw new IllegalArgumentException("scannedCount must not be negative: " + scannedCount);
        }
    }
}
