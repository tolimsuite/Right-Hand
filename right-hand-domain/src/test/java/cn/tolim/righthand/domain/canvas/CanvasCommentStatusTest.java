package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasCommentStatusTest {

    @Test
    void exposesTheWireValuesOfTheSchema() {
        assertEquals("open", CanvasCommentStatus.OPEN.wireValue());
        assertEquals("resolved", CanvasCommentStatus.RESOLVED.wireValue());
    }

    @Test
    void parsesWireValues() {
        assertEquals(CanvasCommentStatus.OPEN, CanvasCommentStatus.fromWire("open"));
        assertEquals(CanvasCommentStatus.RESOLVED, CanvasCommentStatus.fromWire("resolved"));
    }

    @Test
    void rejectsAnUnknownWireValue() {
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE,
                assertThrows(BizException.class, () -> CanvasCommentStatus.fromWire("archived")).errorCode());
    }
}
