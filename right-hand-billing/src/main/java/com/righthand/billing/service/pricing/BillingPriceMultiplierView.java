package com.righthand.billing.service.pricing;

import java.math.BigDecimal;
import java.time.Instant;

public record BillingPriceMultiplierView(
        long id,
        String scopeType,
        String scopeValue,
        BigDecimal multiplier,
        Instant effectiveFrom,
        Instant effectiveTo,
        int priority,
        boolean enabled,
        String description,
        long createdBy,
        Instant createdAt,
        Instant updatedAt,
        boolean effectiveNow) {
}
