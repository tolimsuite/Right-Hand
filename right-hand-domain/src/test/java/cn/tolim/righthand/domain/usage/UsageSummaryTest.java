package cn.tolim.righthand.domain.usage;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UsageSummaryTest {

    @Test
    void carriesEveryTotalsField() {
        UsageSummary summary = new UsageSummary(9, 4, 1, 1, 1, 3, 500L, 300L, 100L);

        assertEquals(9, summary.tasks());
        assertEquals(4, summary.succeeded());
        assertEquals(1, summary.failed());
        assertEquals(1, summary.cancelled());
        assertEquals(1, summary.retrying());
        assertEquals(3, summary.mediaTasks());
        assertEquals(500L, summary.creditsReservedMinor());
        assertEquals(300L, summary.creditsSettledMinor());
        assertEquals(100L, summary.creditsReleasedMinor());
        assertEquals(new UsageSummary(9, 4, 1, 1, 1, 3, 500L, 300L, 100L), summary);
    }

    @Test
    void rejectsNegativeTotals() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new UsageSummary(-1, 0, 0, 0, 0, 0, 0, 0, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new UsageSummary(0, 0, 0, 0, 0, 0, -1, 0, 0)).errorCode());
    }

    @Test
    void dailyCountCarriesTheUtcDayAndTaskCounts() {
        DailyTaskCount count = new DailyTaskCount(LocalDate.parse("2026-12-11"), 5, 2, 1, 1, 1, 2);

        assertEquals(LocalDate.parse("2026-12-11"), count.date());
        assertEquals(5, count.tasks());
        assertEquals(2, count.succeeded());
        assertEquals(1, count.failed());
        assertEquals(1, count.cancelled());
        assertEquals(1, count.retrying());
        assertEquals(2, count.mediaTasks());
        assertEquals(new DailyTaskCount(LocalDate.parse("2026-12-11"), 5, 2, 1, 1, 1, 2), count);
    }

    @Test
    void dailyCountRejectsAMissingDayOrNegativeCounts() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new DailyTaskCount(null, 0, 0, 0, 0, 0, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new DailyTaskCount(LocalDate.parse("2026-12-11"), -1, 0, 0, 0, 0, 0)).errorCode());
    }
}
