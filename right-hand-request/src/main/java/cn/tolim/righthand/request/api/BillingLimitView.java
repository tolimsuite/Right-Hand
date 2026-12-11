package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.billing.BillingLimit;

public record BillingLimitView(String period, String amount) {

    public static BillingLimitView of(BillingLimit limit) {
        return new BillingLimitView(limit.period().name(), limit.amount().toPlainString());
    }
}
