package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.validation.Validate;

public record ChannelCost(Money baseline, Money actual) {

    public ChannelCost {
        Validate.notNull(baseline, "baseline");
        Validate.notNull(actual, "actual");
        if (!baseline.currency().equals(actual.currency())) {
            throw new BizException(CommunalErrorCode.CURRENCY_MISMATCH,
                    baseline.currency().getCurrencyCode(), actual.currency().getCurrencyCode());
        }
    }

    public Money savings() {
        return baseline.minus(actual);
    }
}
