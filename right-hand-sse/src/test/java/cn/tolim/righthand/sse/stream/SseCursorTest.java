package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SseCursorTest {

    @Test
    void absentCursorsResolveToTheStart() {
        assertEquals(SseCursor.NO_CURSOR, SseCursor.resolve(null, null));
        assertEquals(SseCursor.NO_CURSOR, SseCursor.resolve("", ""));
    }

    @Test
    void resolvesTheLastEventIdHeaderAlone() {
        assertEquals(3L, SseCursor.resolve(null, "3"));
    }

    @Test
    void resolvesTheAfterQueryAlone() {
        assertEquals(7L, SseCursor.resolve("7", null));
    }

    @Test
    void prefersTheLargerOfTheQueryAndTheHeader() {
        assertEquals(7L, SseCursor.resolve("7", "3"));
        assertEquals(7L, SseCursor.resolve("3", "7"));
    }

    @Test
    void acceptsAFutureCursor() {
        assertEquals(99L, SseCursor.resolve("99", null));
        assertEquals(Long.MAX_VALUE, SseCursor.resolve(String.valueOf(Long.MAX_VALUE), null));
    }

    @Test
    void rejectsNonNumericOrNegativeCursors() {
        for (String invalid : List.of("abc", "-1", "1.5", " 3")) {
            assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                    () -> SseCursor.resolve(invalid, null)).errorCode(), invalid);
            assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                    () -> SseCursor.resolve(null, invalid)).errorCode(), invalid);
        }
    }
}
