package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasCursorTest {

    @Test
    void keepsFiniteCoordinates() {
        CanvasCursor cursor = new CanvasCursor(1.5, -2.5);

        assertEquals(1.5, cursor.x());
        assertEquals(-2.5, cursor.y());
    }

    @Test
    void rejectsNonFiniteCoordinates() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new CanvasCursor(Double.NaN, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new CanvasCursor(0, Double.POSITIVE_INFINITY)).errorCode());
    }
}
