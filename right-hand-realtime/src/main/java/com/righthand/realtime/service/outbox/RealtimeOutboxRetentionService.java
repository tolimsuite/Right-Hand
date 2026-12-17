package com.righthand.realtime.service.outbox;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class RealtimeOutboxRetentionService {
    private final RealtimeSignalOutboxRetention outbox;
    private final Clock clock;
    private final long retentionHours;
    private final int batchSize;

    public RealtimeOutboxRetentionService(
            RealtimeSignalOutboxRetention outbox,
            Clock clock,
            @Value("${right-hand.realtime.outbox-retention-hours:24}") long retentionHours,
            @Value("${right-hand.realtime.outbox-retention-batch-size:1000}") int batchSize) {
        if (retentionHours < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.outbox-retention-hours must be at least 1: " + retentionHours);
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.outbox-retention-batch-size must be positive: " + batchSize);
        }
        this.outbox = outbox;
        this.clock = clock;
        this.retentionHours = retentionHours;
        this.batchSize = batchSize;
    }

    public long purgeExpired() {
        Instant cutoff = clock.instant().minus(Duration.ofHours(retentionHours));
        long deletedRows = 0;
        int deletedInBatch;
        do {
            deletedInBatch = outbox.deleteCreatedBefore(cutoff, batchSize);
            deletedRows += deletedInBatch;
        } while (deletedInBatch == batchSize);
        return deletedRows;
    }
}
