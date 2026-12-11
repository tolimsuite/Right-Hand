package cn.tolim.righthand.communal.id;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TimesTest {

    @Test
    void formatsAndParsesIso8601Utc() {
        Instant instant = Instant.parse("2026-12-11T02:30:00Z");
        assertEquals("2026-12-11T02:30:00Z", Times.format(instant));
        assertEquals(instant, Times.parse("2026-12-11T02:30:00Z"));
    }

    @Test
    void rejectsMalformedInput() {
        assertThrows(BizException.class, () -> Times.parse("2026-12-11 02:30"));
    }
}
