package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChannelInvocationSummaryTest {

    private static final Instant LAST_SUCCESS = Instant.parse("2026-12-12T01:00:00Z");

    @Test
    void summaryCarriesTheWindowAggregatesAndItsSuccessRate() {
        ChannelInvocationSummary summary = new ChannelInvocationSummary("openai", "gpt-image-1", 4, 3, 1, 250L,
                LAST_SUCCESS, null);

        assertEquals(4, summary.invocations());
        assertEquals(3, summary.successes());
        assertEquals(1, summary.failures());
        assertEquals(250L, summary.averageLatencyMs());
        assertEquals(0.75, summary.successRate());
        assertEquals(LAST_SUCCESS, summary.lastSuccessAt());
        assertNull(summary.lastFailureAt());
    }

    @Test
    void successRateIsZeroWithoutInvocations() {
        ChannelInvocationSummary summary = new ChannelInvocationSummary("openai", "gpt-image-1", 0, 0, 0, 0L,
                null, null);

        assertEquals(0.0, summary.successRate());
    }

    @Test
    void rejectsCountsThatDoNotAddUp() {
        assertThrows(BizException.class,
                () -> new ChannelInvocationSummary("openai", "gpt-image-1", 3, 2, 0, 10L, null, null));
        assertThrows(BizException.class,
                () -> new ChannelInvocationSummary(" ", "gpt-image-1", 1, 1, 0, 10L, null, null));
        assertThrows(BizException.class,
                () -> new ChannelInvocationSummary("openai", null, 1, 1, 0, 10L, null, null));
        assertThrows(BizException.class,
                () -> new ChannelInvocationSummary("openai", "gpt-image-1", -1, 0, 0, 10L, null, null));
        assertThrows(BizException.class,
                () -> new ChannelInvocationSummary("openai", "gpt-image-1", 1, 1, 0, -1L, null, null));
    }
}
