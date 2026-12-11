package cn.tolim.righthand.communal.money;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;

public final class Money implements Comparable<Money> {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

    private final BigDecimal amount;
    private final Currency currency;

    private Money(BigDecimal amount, Currency currency) {
        this.amount = amount;
        this.currency = currency;
    }

    public static Money of(BigDecimal amount, Currency currency) {
        Validate.notNull(amount, "amount");
        Validate.notNull(currency, "currency");
        return new Money(amount.setScale(SCALE, ROUNDING), currency);
    }

    public static Money of(String amount, String currencyCode) {
        return of(parseAmount(amount), currencyOf(currencyCode));
    }

    public static Money of(BigDecimal amount, String currencyCode) {
        return of(amount, currencyOf(currencyCode));
    }

    public static Money zero(Currency currency) {
        return of(BigDecimal.ZERO, currency);
    }

    public static Money zero(String currencyCode) {
        return zero(currencyOf(currencyCode));
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return currency;
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public Money negate() {
        return new Money(amount.negate(), currency);
    }

    public Money multiply(BigDecimal factor) {
        Validate.notNull(factor, "factor");
        return new Money(amount.multiply(factor).setScale(SCALE, ROUNDING), currency);
    }

    public Money multiply(long factor) {
        return multiply(BigDecimal.valueOf(factor));
    }

    public Money divide(BigDecimal divisor) {
        Validate.notNull(divisor, "divisor");
        if (divisor.signum() == 0) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "divisor");
        }
        return new Money(amount.divide(divisor, SCALE, ROUNDING), currency);
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public static Money sum(String currencyCode, Collection<Money> amounts) {
        Validate.notNull(amounts, "amounts");
        Money total = zero(currencyOf(currencyCode));
        for (Money amount : amounts) {
            total = total.plus(amount);
        }
        return total;
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount);
    }

    @JsonValue
    public String toWire() {
        return amount.toPlainString() + " " + currency.getCurrencyCode();
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static Money parse(String wire) {
        String value = Validate.notBlank(wire, "money");
        int split = value.lastIndexOf(' ');
        if (split <= 0 || split == value.length() - 1) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "money");
        }
        return of(value.substring(0, split), value.substring(split + 1));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Money money)) {
            return false;
        }
        return amount.compareTo(money.amount) == 0 && currency.equals(money.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount, currency);
    }

    @Override
    public String toString() {
        return toWire();
    }

    private void requireSameCurrency(Money other) {
        Validate.notNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new BizException(CommunalErrorCode.CURRENCY_MISMATCH,
                    currency.getCurrencyCode(), other.currency.getCurrencyCode());
        }
    }

    private static BigDecimal parseAmount(String amount) {
        try {
            return new BigDecimal(Validate.notBlank(amount, "amount"));
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "amount");
        }
    }

    private static Currency currencyOf(String currencyCode) {
        try {
            return Currency.getInstance(Validate.notBlank(currencyCode, "currencyCode").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "currencyCode");
        }
    }
}
