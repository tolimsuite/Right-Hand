package cn.tolim.righthand.communal.retry;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Duration;

public final class ExponentialBackoff implements BackoffPolicy {

    private final Duration initial;
    private final double multiplier;
    private final Duration max;

    private ExponentialBackoff(Duration initial, double multiplier, Duration max) {
        this.initial = initial;
        this.multiplier = multiplier;
        this.max = max;
    }

    public static ExponentialBackoff of(Duration initial, double multiplier, Duration max) {
        Validate.notNull(initial, "initial");
        Validate.notNull(max, "max");
        if (initial.isNegative() || initial.isZero() || multiplier < 1.0 || max.compareTo(initial) < 0) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "backoff");
        }
        return new ExponentialBackoff(initial, multiplier, max);
    }

    @Override
    public Duration delay(int attempt) {
        if (attempt < 1) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "attempt");
        }
        double nanos = initial.toNanos() * Math.pow(multiplier, attempt - 1);
        if (nanos >= max.toNanos()) {
            return max;
        }
        return Duration.ofNanos((long) nanos);
    }
}
