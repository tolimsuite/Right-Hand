package com.righthand.billing.service.refund;

import java.math.BigDecimal;
import java.util.List;

public record FailureRefundResultView(
        long userId,
        String bizType,
        long bizId,
        BigDecimal totalRefundedAmount,
        List<BillingRefundView> refunds) {
    public FailureRefundResultView {
        refunds = List.copyOf(refunds);
    }
}
