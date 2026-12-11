package cn.tolim.righthand.communal.money;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Collection;

public final class TokenAmount implements Comparable<TokenAmount> {

    private final long value;

    private TokenAmount(long value) {
        this.value = value;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static TokenAmount of(long value) {
        if (value < 0) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "tokenAmount");
        }
        return new TokenAmount(value);
    }

    public static TokenAmount zero() {
        return new TokenAmount(0);
    }

    public long value() {
        return value;
    }

    public boolean isZero() {
        return value == 0;
    }

    public TokenAmount plus(TokenAmount other) {
        return of(Math.addExact(value, Validate.notNull(other, "other").value));
    }

    public TokenAmount minus(TokenAmount other) {
        long result = Math.subtractExact(value, Validate.notNull(other, "other").value);
        if (result < 0) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "tokenAmount");
        }
        return new TokenAmount(result);
    }

    public static TokenAmount sum(Collection<TokenAmount> amounts) {
        Validate.notNull(amounts, "amounts");
        TokenAmount total = zero();
        for (TokenAmount amount : amounts) {
            total = total.plus(amount);
        }
        return total;
    }

    @JsonValue
    public long toWire() {
        return value;
    }

    @Override
    public int compareTo(TokenAmount other) {
        return Long.compare(value, other.value);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TokenAmount tokenAmount && value == tokenAmount.value;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(value);
    }

    @Override
    public String toString() {
        return Long.toString(value);
    }
}
