package com.righthand.billing.service.refund;

import java.math.BigDecimal;
import java.time.Instant;

public record BillingRefundView(
        long id,
        long userId,
        String bizType,
        long bizId,
        String sourceTraceId,
        String refundTraceId,
        String kind,
        BigDecimal amount,
        String reason,
        long operatorUserId,
        Instant createdAt) {
}
