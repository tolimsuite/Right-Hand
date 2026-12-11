package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CursorPageTest {

    @Test
    void buildsFirstAndAfterRequests() {
        assertNull(CursorPageRequest.first().cursor());
        assertEquals(PageRequest.DEFAULT_SIZE, CursorPageRequest.first().size());
        assertEquals("abc", CursorPageRequest.after("abc", 50).cursor());
        assertThrows(BizException.class, () -> CursorPageRequest.after(" ", 10));
        assertThrows(BizException.class, () -> CursorPageRequest.first(0));
    }

    @Test
    void exposesNextCursor() {
        assertTrue(CursorPage.of(List.of(1), "next").hasNext());
        assertFalse(CursorPage.of(List.of(1), null).hasNext());
    }
}
