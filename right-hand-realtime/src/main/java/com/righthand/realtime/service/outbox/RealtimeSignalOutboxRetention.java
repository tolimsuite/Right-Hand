package com.righthand.realtime.service.outbox;

import java.time.Instant;

public interface RealtimeSignalOutboxRetention {
    int deleteCreatedBefore(Instant cutoff, int batchSize);
}
