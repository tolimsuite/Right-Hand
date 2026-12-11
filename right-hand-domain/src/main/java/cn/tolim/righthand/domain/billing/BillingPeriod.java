package cn.tolim.righthand.domain.billing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

public enum BillingPeriod {

    DAILY,
    WEEKLY,
    MONTHLY;

    public TimeRange window(Instant now) {
        LocalDate today = Validate.notNull(now, "now").atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate firstDay = switch (this) {
            case DAILY -> today;
            case WEEKLY -> today.minusDays(today.getDayOfWeek().getValue() - 1L);
            case MONTHLY -> today.withDayOfMonth(1);
        };
        LocalDate dayAfterWindow = switch (this) {
            case DAILY -> firstDay.plusDays(1);
            case WEEKLY -> firstDay.plusWeeks(1);
            case MONTHLY -> firstDay.plusMonths(1);
        };
        return new TimeRange(startOfDay(firstDay), startOfDay(dayAfterWindow));
    }

    public static BillingPeriod fromWire(String wireValue) {
        for (BillingPeriod period : values()) {
            if (period.name().equals(wireValue)) {
                return period;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }

    private static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
