package com.righthand.billing.service.ledger;

import java.math.BigDecimal;
import java.time.Instant;

public record LedgerEntryView(
        long id,
        long userId,
        String traceId,
        String changeType,
        BigDecimal amount,
        BigDecimal availableBefore,
        BigDecimal availableAfter,
        BigDecimal frozenBefore,
        BigDecimal frozenAfter,
        String bizType,
        long bizId,
        String reason,
        Long operatorUserId,
        Instant createdAt) {
}
