package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UsageWindowTest {

    @Test
    void acceptsAWindowSpanningExactlyThreeHundredSixtySixDays() {
        UsageWindow window = new UsageWindow(Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2027-01-02T00:00:00Z"));

        assertEquals(366, window.utcDays().size());
    }

    @Test
    void rejectsAWindowLongerThanThreeHundredSixtySixDays() {
        BizException exception = assertThrows(BizException.class,
                () -> new UsageWindow(Instant.parse("2026-01-01T00:00:00Z"),
                        Instant.parse("2027-01-02T00:00:01Z")));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void rejectsAWindowSpanningMoreThanThreeHundredSixtySixUtcDays() {
        BizException exception = assertThrows(BizException.class,
                () -> new UsageWindow(Instant.parse("2026-01-01T12:00:00Z"),
                        Instant.parse("2027-01-02T12:00:00Z")));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void rejectsABackwardsWindow() {
        BizException exception = assertThrows(BizException.class,
                () -> new UsageWindow(Instant.parse("2026-12-12T00:00:00Z"), Instant.parse("2026-12-11T00:00:00Z")));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("from"), exception.arguments());
    }

    @Test
    void rejectsMissingBounds() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new UsageWindow(null, Instant.now())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new UsageWindow(Instant.now(), null)).errorCode());
    }

    @Test
    void coversEveryUtcDayTouchedByTheWindow() {
        UsageWindow window = new UsageWindow(Instant.parse("2026-12-11T23:00:00Z"),
                Instant.parse("2026-12-13T01:00:00Z"));

        assertEquals(List.of(LocalDate.parse("2026-12-11"), LocalDate.parse("2026-12-12"),
                LocalDate.parse("2026-12-13")), window.utcDays());
    }

    @Test
    void anEmptyWindowCoversNoDay() {
        Instant instant = Instant.parse("2026-12-11T23:00:00Z");

        assertEquals(List.of(), new UsageWindow(instant, instant).utcDays());
    }
}
