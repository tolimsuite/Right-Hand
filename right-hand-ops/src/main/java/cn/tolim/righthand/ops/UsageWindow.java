package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

public record UsageWindow(Instant fromInclusive, Instant toExclusive) {

    public static final Duration MAX_LENGTH = Duration.ofDays(366);
    public static final int MAX_DAYS = 366;

    public UsageWindow {
        Validate.notNull(fromInclusive, "from");
        Validate.notNull(toExclusive, "to");
        if (fromInclusive.isAfter(toExclusive)) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "from");
        }
        if (Duration.between(fromInclusive, toExclusive).compareTo(MAX_LENGTH) > 0) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "to");
        }
        if (utcDays(fromInclusive, toExclusive).size() > MAX_DAYS) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "to");
        }
    }

    public List<LocalDate> utcDays() {
        return utcDays(fromInclusive, toExclusive);
    }

    private static List<LocalDate> utcDays(Instant from, Instant to) {
        if (from.equals(to)) {
            return List.of();
        }
        LocalDate lastDay = to.minusNanos(1).atZone(ZoneOffset.UTC).toLocalDate();
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate day = from.atZone(ZoneOffset.UTC).toLocalDate(); !day.isAfter(lastDay); day = day.plusDays(1)) {
            days.add(day);
        }
        return List.copyOf(days);
    }
}
