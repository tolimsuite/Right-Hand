package com.righthand.realtime.service.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.realtime",
        name = "outbox-retention-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RealtimeOutboxRetentionScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(RealtimeOutboxRetentionScheduler.class);

    private final RealtimeOutboxRetentionService retentionService;

    public RealtimeOutboxRetentionScheduler(
            RealtimeOutboxRetentionService retentionService,
            @Value("${right-hand.realtime.outbox-retention-delay-ms:3600000}") long delayMs) {
        if (delayMs <= 0) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.outbox-retention-delay-ms must be positive: " + delayMs);
        }
        this.retentionService = retentionService;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.realtime.outbox-retention-delay-ms:3600000}",
            initialDelayString = "${right-hand.realtime.outbox-retention-delay-ms:3600000}")
    public void purgeExpiredOutboxSignals() {
        long deletedRows = retentionService.purgeExpired();
        if (deletedRows > 0) {
            LOG.info("Realtime outbox retention purge completed deletedRows={}", deletedRows);
        }
    }
}
