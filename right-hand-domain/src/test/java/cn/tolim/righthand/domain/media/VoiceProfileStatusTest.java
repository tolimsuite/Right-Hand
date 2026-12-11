package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VoiceProfileStatusTest {

    @Test
    void exposesTheThreeWireValues() {
        assertEquals("READY", VoiceProfileStatus.READY.wireValue());
        assertEquals("PENDING", VoiceProfileStatus.PENDING.wireValue());
        assertEquals("DISABLED", VoiceProfileStatus.DISABLED.wireValue());
    }

    @Test
    void resolvesEachWireValue() {
        for (VoiceProfileStatus status : VoiceProfileStatus.values()) {
            assertEquals(status, VoiceProfileStatus.fromWire(status.wireValue()));
        }
    }

    @Test
    void rejectsAnUnknownWireValue() {
        BizException exception = assertThrows(BizException.class, () -> VoiceProfileStatus.fromWire("ready"));

        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, exception.errorCode());
    }
}
