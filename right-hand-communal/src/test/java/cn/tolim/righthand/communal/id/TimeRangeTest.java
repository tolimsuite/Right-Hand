package cn.tolim.righthand.communal.id;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimeRangeTest {

    private static final Instant START = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant END = Instant.parse("2026-12-12T00:00:00Z");

    @Test
    void containsStartInclusiveAndEndExclusive() {
        TimeRange range = new TimeRange(START, END);
        assertTrue(range.contains(START));
        assertTrue(range.contains(END.minusMillis(1)));
        assertFalse(range.contains(END));
        assertFalse(range.contains(START.minusMillis(1)));
    }

    @Test
    void exposesDurationAndRejectsEmptyRange() {
        assertEquals(Duration.ofDays(1), new TimeRange(START, END).duration());
        assertThrows(BizException.class, () -> new TimeRange(END, START));
        assertThrows(BizException.class, () -> new TimeRange(START, START));
    }
}
