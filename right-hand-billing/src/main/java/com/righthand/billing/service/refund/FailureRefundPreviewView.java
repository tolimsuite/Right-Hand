package com.righthand.billing.service.refund;

import java.math.BigDecimal;
import java.util.List;

public record FailureRefundPreviewView(
        long userId,
        String bizType,
        long bizId,
        BigDecimal frozenAmount,
        BigDecimal settledAmount,
        BigDecimal refundedAmount,
        BigDecimal outstandingFrozenAmount,
        BigDecimal netConsumedAmount,
        BigDecimal eligibleAmount,
        String refundKind,
        List<FailureRefundTracePreviewView> traces) {
    public FailureRefundPreviewView {
        traces = List.copyOf(traces);
    }
}
