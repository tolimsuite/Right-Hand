package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StoryboardStatusTest {

    @Test
    void exposesTheWireValuesOfTheSchema() {
        assertEquals("draft", StoryboardStatus.DRAFT.wireValue());
        assertEquals("active", StoryboardStatus.ACTIVE.wireValue());
        assertEquals("archived", StoryboardStatus.ARCHIVED.wireValue());
    }

    @Test
    void parsesWireValues() {
        assertEquals(StoryboardStatus.DRAFT, StoryboardStatus.fromWire("draft"));
        assertEquals(StoryboardStatus.ACTIVE, StoryboardStatus.fromWire("active"));
        assertEquals(StoryboardStatus.ARCHIVED, StoryboardStatus.fromWire("archived"));
    }

    @Test
    void rejectsAnUnknownWireValue() {
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE,
                assertThrows(BizException.class, () -> StoryboardStatus.fromWire("paused")).errorCode());
    }
}
