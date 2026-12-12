package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeaseRecordTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final String TOKEN = "token-a";

    @Test
    void reportsActivityAgainstTheExpiry() {
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", TOKEN,
                NOW.plusSeconds(30));

        assertTrue(lease.activeAt(NOW));
        assertFalse(lease.activeAt(NOW.plusSeconds(30)));
    }

    @Test
    void rejectsBlankHolder() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), Id.generate(), "", TOKEN, NOW)).errorCode());
    }

    @Test
    void rejectsOverlongHolder() {
        String tooLong = "h".repeat(LeaseRecord.MAX_HOLDER_LENGTH + 1);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), Id.generate(), tooLong, TOKEN, NOW)).errorCode());
    }

    @Test
    void rejectsOverlongToken() {
        String tooLong = "t".repeat(LeaseRecord.MAX_TOKEN_LENGTH + 1);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), Id.generate(), "session-a", tooLong, NOW)).errorCode());
    }

    @Test
    void acceptsALeaseWithoutToken() {
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", null, NOW);

        assertNull(lease.token());
    }

    @Test
    void rejectsMissingExpiry() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), Id.generate(), "session-a", TOKEN, null)).errorCode());
    }

    @Test
    void rejectsMissingNode() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new LeaseRecord(Id.generate(), null, "session-a", TOKEN, NOW)).errorCode());
    }

    @Test
    void activityCheckRejectsMissingInstant() {
        LeaseRecord lease = new LeaseRecord(Id.generate(), Id.generate(), "session-a", TOKEN, NOW);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> lease.activeAt(null)).errorCode());
    }
}
