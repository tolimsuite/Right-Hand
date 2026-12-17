package com.righthand.billing.service.adjustment;

import java.math.BigDecimal;
import java.time.Instant;

public record BillingAdjustmentView(
        long id,
        long userId,
        String traceId,
        String direction,
        BigDecimal amount,
        String reason,
        long operatorUserId,
        String idempotencyKey,
        BigDecimal availableBefore,
        BigDecimal availableAfter,
        Instant createdAt) {
}
