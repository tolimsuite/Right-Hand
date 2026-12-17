package com.righthand.billing.service.quote;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CreditConsumeView(
        long userId,
        String bizType,
        long bizId,
        String latestTraceId,
        List<String> traceIds,
        int entryCount,
        BigDecimal frozenAmount,
        BigDecimal settledAmount,
        BigDecimal refundedAmount,
        BigDecimal adjustedAmount,
        BigDecimal netChangeAmount,
        BigDecimal netConsumedAmount,
        Instant firstAt,
        Instant lastAt) {
    public CreditConsumeView {
        traceIds = List.copyOf(traceIds);
    }
}
