package cn.tolim.righthand.domain.billing;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.validation.Validate;

import java.math.BigDecimal;
import java.time.Instant;

public record BillingLimit(Id limitId, Id walletId, BillingPeriod period, BigDecimal amount,
                           Instant createdAt, Instant updatedAt) {

    public static final int MAX_INTEGER_DIGITS = 16;

    public BillingLimit {
        Validate.notNull(limitId, "limitId");
        Validate.notNull(walletId, "walletId");
        Validate.notNull(period, "period");
        Validate.notNull(amount, "amount");
        amount = amount.setScale(Money.SCALE, Money.ROUNDING);
        Validate.isTrue(amount.signum() > 0, CommunalErrorCode.INVALID_ARGUMENT, "amount");
        Validate.isTrue(amount.precision() - amount.scale() <= MAX_INTEGER_DIGITS,
                CommunalErrorCode.INVALID_ARGUMENT, "amount");
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
    }

    public long amountMinor() {
        return amount.movePointRight(Money.SCALE).longValueExact();
    }

    public boolean wouldExceed(long spentMinor, long scheduledMinor) {
        Validate.range(spentMinor, "spentMinor", 0, Long.MAX_VALUE);
        Validate.range(scheduledMinor, "scheduledMinor", 0, Long.MAX_VALUE);
        long limitMinor = amountMinor();
        return spentMinor > limitMinor || scheduledMinor > limitMinor - spentMinor;
    }
}
