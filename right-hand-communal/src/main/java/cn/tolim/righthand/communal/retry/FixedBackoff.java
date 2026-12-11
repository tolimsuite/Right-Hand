package cn.tolim.righthand.communal.retry;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Duration;

public final class FixedBackoff implements BackoffPolicy {

    private final Duration delay;

    private FixedBackoff(Duration delay) {
        this.delay = delay;
    }

    public static FixedBackoff of(Duration delay) {
        Validate.notNull(delay, "delay");
        if (delay.isNegative() || delay.isZero()) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "delay");
        }
        return new FixedBackoff(delay);
    }

    @Override
    public Duration delay(int attempt) {
        if (attempt < 1) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "attempt");
        }
        return delay;
    }
}
