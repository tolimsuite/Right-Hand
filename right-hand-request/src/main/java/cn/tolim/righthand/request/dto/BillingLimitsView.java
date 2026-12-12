package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.billing.BillingLimit;

import java.util.List;

public record BillingLimitsView(List<BillingLimitView> limits) {

    public static BillingLimitsView of(List<BillingLimit> limits) {
        return new BillingLimitsView(limits.stream().map(BillingLimitView::of).toList());
    }
}
