package com.righthand.billing.service.account;

import java.math.BigDecimal;
import java.time.Instant;

public record BillingAccountSummaryView(
        long accountCount,
        BigDecimal totalAvailableBalance,
        BigDecimal totalFrozenBalance,
        BigDecimal totalBalance,
        long positiveAvailableAccountCount,
        long frozenAccountCount,
        Instant generatedAt) {
}
