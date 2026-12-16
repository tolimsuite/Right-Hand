package com.righthand.billing.service;

import java.math.BigDecimal;

public record BillingQuoteLineView(
        String code, String label, int quantity, BigDecimal unitAmount, BigDecimal amount) {
}
