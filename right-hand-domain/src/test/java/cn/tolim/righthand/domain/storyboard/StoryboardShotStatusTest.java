package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StoryboardShotStatusTest {

    @Test
    void exposesTheWireValuesOfTheSchema() {
        assertEquals("draft", StoryboardShotStatus.DRAFT.wireValue());
        assertEquals("ready", StoryboardShotStatus.READY.wireValue());
        assertEquals("failed", StoryboardShotStatus.FAILED.wireValue());
    }

    @Test
    void parsesWireValues() {
        assertEquals(StoryboardShotStatus.DRAFT, StoryboardShotStatus.fromWire("draft"));
        assertEquals(StoryboardShotStatus.READY, StoryboardShotStatus.fromWire("ready"));
        assertEquals(StoryboardShotStatus.FAILED, StoryboardShotStatus.fromWire("failed"));
    }

    @Test
    void rejectsAnUnknownWireValue() {
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE,
                assertThrows(BizException.class, () -> StoryboardShotStatus.fromWire("rendering")).errorCode());
    }
}
