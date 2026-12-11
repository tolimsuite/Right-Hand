package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WatermarkPositionTest {

    @Test
    void exposesTheFiveWireValuesInOrder() {
        assertEquals(List.of("top-left", "top-right", "bottom-left", "bottom-right", "center"),
                List.of(WatermarkPosition.TOP_LEFT.wireValue(), WatermarkPosition.TOP_RIGHT.wireValue(),
                        WatermarkPosition.BOTTOM_LEFT.wireValue(), WatermarkPosition.BOTTOM_RIGHT.wireValue(),
                        WatermarkPosition.CENTER.wireValue()));
    }

    @Test
    void resolvesEachWireValue() {
        for (WatermarkPosition position : WatermarkPosition.values()) {
            assertEquals(position, WatermarkPosition.fromWire(position.wireValue()));
        }
    }

    @Test
    void rejectsAnUnknownWireValue() {
        BizException exception = assertThrows(BizException.class, () -> WatermarkPosition.fromWire("middle"));

        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, exception.errorCode());
        assertEquals(List.of("middle"), exception.arguments());
    }
}
