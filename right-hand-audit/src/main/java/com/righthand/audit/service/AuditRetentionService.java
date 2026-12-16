package com.righthand.audit.service;

import com.righthand.audit.infrastructure.persistence.AuditLogRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditRetentionService {
    private final AuditLogRepository auditLogRepository;
    private final Clock clock;
    private final long retentionDays;

    public AuditRetentionService(
            AuditLogRepository auditLogRepository,
            Clock clock,
            @Value("${right-hand.audit.retention-days:90}") long retentionDays) {
        if (retentionDays < 1) {
            throw new IllegalArgumentException("right-hand.audit.retention-days must be at least 1");
        }
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
        this.retentionDays = retentionDays;
    }

    @Transactional
    public long purgeExpired() {
        Instant cutoff = clock.instant().minus(Duration.ofDays(retentionDays));
        return auditLogRepository.deleteExpiredBefore(cutoff);
    }
}
