package com.righthand.billing.service.pricing;

import java.math.BigDecimal;
import java.time.Instant;

public record SaveBillingMultiplierCommand(
        String scopeType,
        String scopeValue,
        BigDecimal multiplier,
        Instant effectiveFrom,
        Instant effectiveTo,
        Integer priority,
        Boolean enabled,
        String description) {
}
