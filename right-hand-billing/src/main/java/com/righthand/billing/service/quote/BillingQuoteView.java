package com.righthand.billing.service.quote;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record BillingQuoteView(
        Long id,
        Long userId,
        Instant createdAt,
        long modelId,
        String modelCode,
        String modelDisplayName,
        String capability,
        int quantity,
        BigDecimal unitCost,
        BigDecimal multiplier,
        Long multiplierRuleId,
        BigDecimal unitPrice,
        BigDecimal baseAmount,
        BigDecimal multiplierAdjustment,
        BigDecimal amount,
        BigDecimal preHoldAmount,
        boolean free,
        boolean persisted,
        List<BillingQuoteLineView> breakdown) {
    public BillingQuoteView {
        breakdown = List.copyOf(breakdown);
    }
}
