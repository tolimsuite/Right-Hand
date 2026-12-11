package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeaseRecordTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void reportsActivityAgainstTheExpiry() {
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", NOW.plusSeconds(30));

        assertTrue(lease.activeAt(NOW));
        assertFalse(lease.activeAt(NOW.plusSeconds(30)));
    }

    @Test
    void rejectsBlankHolder() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), Id.generate(), "", NOW)).errorCode());
    }

    @Test
    void rejectsOverlongHolder() {
        String tooLong = "h".repeat(LeaseRecord.MAX_HOLDER_LENGTH + 1);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), Id.generate(), tooLong, NOW)).errorCode());
    }

    @Test
    void rejectsMissingExpiry() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), Id.generate(), "session-a", null)).errorCode());
    }

    @Test
    void rejectsMissingNode() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), null, "session-a", NOW)).errorCode());
    }

    @Test
    void activityCheckRejectsMissingInstant() {
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", NOW);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> lease.activeAt(null)).errorCode());
    }
}
