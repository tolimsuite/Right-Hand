package com.righthand.billing.service;

import java.math.BigDecimal;
import java.time.Instant;

public record BillingAccountDetailView(
        BillingAccountAdminView account,
        long ledgerEntryCount,
        long quoteCount,
        long adjustmentCount,
        long refundCount,
        BigDecimal frozenAmount,
        BigDecimal settledAmount,
        BigDecimal refundedAmount,
        BigDecimal adjustedAmount,
        BigDecimal netConsumedAmount,
        Instant firstLedgerAt,
        Instant lastLedgerAt) {
}
