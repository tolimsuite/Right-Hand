package com.righthand.audit.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.audit", name = "retention-enabled", havingValue = "true", matchIfMissing = true)
public class AuditRetentionScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(AuditRetentionScheduler.class);

    private final AuditRetentionService auditRetentionService;

    public AuditRetentionScheduler(
            AuditRetentionService auditRetentionService,
            @Value("${right-hand.audit.retention-delay-ms:3600000}") long delayMs) {
        if (delayMs <= 0) {
            throw new IllegalArgumentException("right-hand.audit.retention-delay-ms must be positive");
        }
        this.auditRetentionService = auditRetentionService;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.audit.retention-delay-ms:3600000}",
            initialDelayString = "${right-hand.audit.retention-delay-ms:3600000}")
    public void purgeExpiredAuditLogs() {
        long deletedRows = auditRetentionService.purgeExpired();
        if (deletedRows > 0) {
            LOG.info("Audit retention purge completed deletedRows={}", deletedRows);
        }
    }
}
