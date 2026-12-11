package cn.tolim.righthand.communal.id;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Duration;
import java.time.Instant;

public record TimeRange(Instant startInclusive, Instant endExclusive) {

    public TimeRange {
        Validate.notNull(startInclusive, "startInclusive");
        Validate.notNull(endExclusive, "endExclusive");
        if (!startInclusive.isBefore(endExclusive)) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "timeRange");
        }
    }

    public boolean contains(Instant instant) {
        return !instant.isBefore(startInclusive) && instant.isBefore(endExclusive);
    }

    public Duration duration() {
        return Duration.between(startInclusive, endExclusive);
    }
}
