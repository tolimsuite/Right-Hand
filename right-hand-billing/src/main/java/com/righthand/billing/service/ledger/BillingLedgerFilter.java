package com.righthand.billing.service.ledger;

import java.time.Instant;

public record BillingLedgerFilter(
        String bizType, String changeType, Instant from, Instant to) {
    public static BillingLedgerFilter none() {
        return new BillingLedgerFilter(null, null, null, null);
    }
}
