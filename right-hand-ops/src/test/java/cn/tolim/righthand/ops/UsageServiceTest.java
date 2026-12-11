package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.usage.DailyTaskCount;
import cn.tolim.righthand.domain.usage.UsageQuery;
import cn.tolim.righthand.domain.usage.UsageSummary;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UsageServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");
    private static final Id WALLET_ID = Id.generate();

    private final StubUsageQuery usageQuery = new StubUsageQuery();
    private final UsageService service = new UsageService(usageQuery, WALLET_ID,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void summaryDefaultsToTheLastThirtyDays() {
        UsageSummary summary = new UsageSummary(4, 2, 1, 0, 1, 1, 500L, 300L, 100L);
        usageQuery.summary = summary;

        assertEquals(summary, service.summary(null, null));
        assertEquals(WALLET_ID, usageQuery.summaryWalletId);
        assertEquals(Instant.parse("2026-11-11T12:00:00Z"), usageQuery.summaryFrom);
        assertEquals(NOW, usageQuery.summaryTo);
    }

    @Test
    void summaryUsesNowAsTheEndWhenOnlyTheStartIsGiven() {
        service.summary(Instant.parse("2026-12-01T00:00:00Z"), null);

        assertEquals(Instant.parse("2026-12-01T00:00:00Z"), usageQuery.summaryFrom);
        assertEquals(NOW, usageQuery.summaryTo);
    }

    @Test
    void summaryUsesThirtyDaysBeforeTheEndWhenOnlyTheEndIsGiven() {
        service.summary(null, Instant.parse("2026-12-10T00:00:00Z"));

        assertEquals(Instant.parse("2026-11-10T00:00:00Z"), usageQuery.summaryFrom);
        assertEquals(Instant.parse("2026-12-10T00:00:00Z"), usageQuery.summaryTo);
    }

    @Test
    void summaryRejectsABackwardsRange() {
        BizException exception = assertThrows(BizException.class,
                () -> service.summary(Instant.parse("2026-12-12T00:00:00Z"), Instant.parse("2026-12-11T00:00:00Z")));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void summaryRejectsARangeLongerThanThreeHundredSixtySixDays() {
        BizException exception = assertThrows(BizException.class,
                () -> service.summary(Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2026-12-11T00:00:00Z")));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void dailyTaskCountsFillDaysWithoutTasksWithZerosInUtcOrder() {
        usageQuery.daily = List.of(new DailyTaskCount(LocalDate.parse("2026-12-12"), 3, 2, 1, 0, 0, 1));

        List<DailyTaskCount> series = service.dailyTaskCounts(Instant.parse("2026-12-11T00:00:00Z"),
                Instant.parse("2026-12-14T00:00:00Z"));

        assertEquals(List.of(
                new DailyTaskCount(LocalDate.parse("2026-12-11"), 0, 0, 0, 0, 0, 0),
                new DailyTaskCount(LocalDate.parse("2026-12-12"), 3, 2, 1, 0, 0, 1),
                new DailyTaskCount(LocalDate.parse("2026-12-13"), 0, 0, 0, 0, 0, 0)), series);
    }

    @Test
    void dailyTaskCountsOfAnEmptyWindowAreEmpty() {
        Instant instant = Instant.parse("2026-12-11T00:00:00Z");

        assertEquals(List.of(), service.dailyTaskCounts(instant, instant));
    }

    private static final class StubUsageQuery implements UsageQuery {

        private UsageSummary summary = new UsageSummary(0, 0, 0, 0, 0, 0, 0, 0, 0);
        private List<DailyTaskCount> daily = List.of();
        private Id summaryWalletId;
        private Instant summaryFrom;
        private Instant summaryTo;

        @Override
        public UsageSummary summary(Id walletId, Instant fromInclusive, Instant toExclusive) {
            summaryWalletId = walletId;
            summaryFrom = fromInclusive;
            summaryTo = toExclusive;
            return summary;
        }

        @Override
        public List<DailyTaskCount> dailyTaskCounts(Instant fromInclusive, Instant toExclusive) {
            return daily;
        }

        @Override
        public long spentMinor(Id walletId, Instant fromInclusive, Instant toExclusive) {
            throw new AssertionError("spentMinor must not be called");
        }
    }
}
