package com.righthand.billing.service;

import java.math.BigDecimal;

public record FailureRefundTracePreviewView(
        String traceId,
        long userId,
        BigDecimal frozenAmount,
        BigDecimal settledAmount,
        BigDecimal refundedAmount,
        BigDecimal outstandingFrozenAmount,
        BigDecimal netConsumedAmount,
        BigDecimal eligibleAmount,
        String refundKind) {
}
