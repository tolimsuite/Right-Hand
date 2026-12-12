package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TimelineTrackTypeTest {

    @Test
    void exposesTheWireValuesOfTheSchema() {
        assertEquals("video", TimelineTrackType.VIDEO.wireValue());
        assertEquals("audio", TimelineTrackType.AUDIO.wireValue());
        assertEquals("subtitle", TimelineTrackType.SUBTITLE.wireValue());
    }

    @Test
    void parsesWireValues() {
        assertEquals(TimelineTrackType.VIDEO, TimelineTrackType.fromWire("video"));
        assertEquals(TimelineTrackType.AUDIO, TimelineTrackType.fromWire("audio"));
        assertEquals(TimelineTrackType.SUBTITLE, TimelineTrackType.fromWire("subtitle"));
    }

    @Test
    void rejectsAnUnknownWireValue() {
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE,
                assertThrows(BizException.class, () -> TimelineTrackType.fromWire("effect")).errorCode());
    }
}
