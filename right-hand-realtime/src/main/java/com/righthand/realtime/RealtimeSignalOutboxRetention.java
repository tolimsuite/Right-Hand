package com.righthand.realtime;

import java.time.Instant;

public interface RealtimeSignalOutboxRetention {
    int deleteCreatedBefore(Instant cutoff, int batchSize);
}
