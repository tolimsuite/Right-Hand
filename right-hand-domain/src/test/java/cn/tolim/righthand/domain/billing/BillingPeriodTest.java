package cn.tolim.righthand.domain.billing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.TimeRange;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BillingPeriodTest {

    @Test
    void dailyWindowRunsFromUtcMidnightToTheNextMidnight() {
        TimeRange window = BillingPeriod.DAILY.window(Instant.parse("2026-12-11T15:30:00Z"));

        assertEquals(new TimeRange(Instant.parse("2026-12-11T00:00:00Z"), Instant.parse("2026-12-12T00:00:00Z")),
                window);
    }

    @Test
    void weeklyWindowStartsOnTheIsoMonday() {
        TimeRange window = BillingPeriod.WEEKLY.window(Instant.parse("2026-12-11T15:30:00Z"));

        assertEquals(new TimeRange(Instant.parse("2026-12-07T00:00:00Z"), Instant.parse("2026-12-14T00:00:00Z")),
                window);
        assertEquals(new TimeRange(Instant.parse("2026-12-07T00:00:00Z"), Instant.parse("2026-12-14T00:00:00Z")),
                BillingPeriod.WEEKLY.window(Instant.parse("2026-12-07T00:00:00Z")));
    }

    @Test
    void monthlyWindowRunsFromTheFirstUtcDayToTheNextMonth() {
        TimeRange window = BillingPeriod.MONTHLY.window(Instant.parse("2026-12-11T15:30:00Z"));

        assertEquals(new TimeRange(Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z")),
                window);
    }

    @Test
    void parsesWireValues() {
        assertEquals(BillingPeriod.DAILY, BillingPeriod.fromWire("DAILY"));
        assertEquals(BillingPeriod.WEEKLY, BillingPeriod.fromWire("WEEKLY"));
        assertEquals(BillingPeriod.MONTHLY, BillingPeriod.fromWire("MONTHLY"));
    }

    @Test
    void rejectsAnUnknownWireValue() {
        BizException exception = assertThrows(BizException.class, () -> BillingPeriod.fromWire("YEARLY"));

        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, exception.errorCode());
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, assertThrows(BizException.class,
                () -> BillingPeriod.fromWire(null)).errorCode());
    }

    @Test
    void rejectsAMissingNow() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> BillingPeriod.DAILY.window(null)).errorCode());
    }
}
