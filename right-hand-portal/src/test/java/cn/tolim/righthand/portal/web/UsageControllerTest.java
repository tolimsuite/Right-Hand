package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.usage.DailyTaskCount;
import cn.tolim.righthand.domain.usage.UsageQuery;
import cn.tolim.righthand.domain.usage.UsageSummary;
import cn.tolim.righthand.ops.UsageService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class UsageControllerTest {

    private static final Id WALLET_ID = Id.generate();
    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    private final StubUsageQuery usageQuery = new StubUsageQuery();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new UsageController(new UsageService(usageQuery, WALLET_ID,
                    Clock.fixed(NOW, ZoneOffset.UTC))))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void summaryReturnsTheTotalsOfTheDefaultWindow() throws Exception {
        usageQuery.summary = new UsageSummary(9, 4, 1, 1, 1, 3, 500L, 300L, 100L);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks").value(9))
                .andExpect(jsonPath("$.succeeded").value(4))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.cancelled").value(1))
                .andExpect(jsonPath("$.retrying").value(1))
                .andExpect(jsonPath("$.mediaTasks").value(3))
                .andExpect(jsonPath("$.creditsReserved").value("5.00"))
                .andExpect(jsonPath("$.creditsSettled").value("3.00"))
                .andExpect(jsonPath("$.creditsReleased").value("1.00"));

        assertEquals(Instant.parse("2026-11-11T12:00:00Z"), usageQuery.summaryFrom);
        assertEquals(NOW, usageQuery.summaryTo);
    }

    @Test
    void summaryAcceptsRfc3339InstantsWithOffsets() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/summary")
                        .param("from", "2026-12-01T00:00:00Z")
                        .param("to", "2026-12-10T08:00:00+08:00"))
                .andExpect(status().isOk());

        assertEquals(Instant.parse("2026-12-01T00:00:00Z"), usageQuery.summaryFrom);
        assertEquals(Instant.parse("2026-12-10T00:00:00Z"), usageQuery.summaryTo);
    }

    @Test
    void summaryRejectsAMalformedInstant() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/summary").param("from", "yesterday"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/summary").param("to", "2026-12-11"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void summaryRejectsABackwardsRange() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/summary")
                        .param("from", "2026-12-11T00:00:00Z")
                        .param("to", "2026-12-10T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void summaryRejectsARangeLongerThanThreeHundredSixtySixDays() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/summary")
                        .param("from", "2025-01-01T00:00:00Z")
                        .param("to", "2026-12-11T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void dailyReturnsDenseUtcBucketsInOrder() throws Exception {
        usageQuery.daily = List.of(new DailyTaskCount(LocalDate.parse("2026-12-12"), 3, 2, 1, 0, 0, 1));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/tasks/daily")
                        .param("from", "2026-12-11T00:00:00Z")
                        .param("to", "2026-12-14T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days.length()").value(3))
                .andExpect(jsonPath("$.days[0].date").value("2026-12-11"))
                .andExpect(jsonPath("$.days[0].tasks").value(0))
                .andExpect(jsonPath("$.days[1].date").value("2026-12-12"))
                .andExpect(jsonPath("$.days[1].tasks").value(3))
                .andExpect(jsonPath("$.days[1].succeeded").value(2))
                .andExpect(jsonPath("$.days[1].failed").value(1))
                .andExpect(jsonPath("$.days[1].mediaTasks").value(1))
                .andExpect(jsonPath("$.days[2].date").value("2026-12-13"));
    }

    @Test
    void dailyDefaultsToTheLastThirtyDays() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/tasks/daily"))
                .andExpect(status().isOk());

        assertEquals(Instant.parse("2026-11-11T12:00:00Z"), usageQuery.dailyFrom);
        assertEquals(NOW, usageQuery.dailyTo);
    }

    @Test
    void dailyRejectsAMalformedInstant() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/usage/tasks/daily").param("from", "not-a-time"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static final class StubUsageQuery implements UsageQuery {

        private UsageSummary summary = new UsageSummary(0, 0, 0, 0, 0, 0, 0, 0, 0);
        private List<DailyTaskCount> daily = List.of();
        private Instant summaryFrom;
        private Instant summaryTo;
        private Instant dailyFrom;
        private Instant dailyTo;

        @Override
        public UsageSummary summary(Id walletId, Instant fromInclusive, Instant toExclusive) {
            summaryFrom = fromInclusive;
            summaryTo = toExclusive;
            return summary;
        }

        @Override
        public List<DailyTaskCount> dailyTaskCounts(Instant fromInclusive, Instant toExclusive) {
            dailyFrom = fromInclusive;
            dailyTo = toExclusive;
            return daily;
        }

        @Override
        public long spentMinor(Id walletId, Instant fromInclusive, Instant toExclusive) {
            throw new AssertionError("spentMinor must not be called");
        }
    }
}
