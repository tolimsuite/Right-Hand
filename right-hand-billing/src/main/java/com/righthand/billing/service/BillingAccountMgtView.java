package com.righthand.billing.service;

import java.math.BigDecimal;
import java.time.Instant;

public record BillingAccountMgtView(
        long userId,
        BigDecimal availableBalance,
        BigDecimal frozenBalance,
        BigDecimal totalBalance,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
