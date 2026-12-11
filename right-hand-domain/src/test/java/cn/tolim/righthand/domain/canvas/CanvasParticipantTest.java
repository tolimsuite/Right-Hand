package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasParticipantTest {

    private static final Instant LAST_SEEN_AT = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void delegatesToTheHeartbeatUpdate() {
        Id nodeId = Id.generate();
        CanvasParticipantUpdate update = new CanvasParticipantUpdate("participant-1", "Ada",
                new CanvasCursor(1, 2), List.of(nodeId));

        CanvasParticipant participant = new CanvasParticipant(update, LAST_SEEN_AT);

        assertEquals("participant-1", participant.participantId());
        assertEquals("Ada", participant.displayName());
        assertEquals(new CanvasCursor(1, 2), participant.cursor());
        assertEquals(List.of(nodeId), participant.selectedNodeIds());
        assertEquals(LAST_SEEN_AT, participant.lastSeenAt());
        assertNull(new CanvasParticipant(new CanvasParticipantUpdate("participant-2", null, null, null),
                LAST_SEEN_AT).displayName());
    }

    @Test
    void rejectsAMissingUpdateOrLastSeenInstant() {
        CanvasParticipantUpdate update = new CanvasParticipantUpdate("participant-1", null, null, null);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new CanvasParticipant(null, LAST_SEEN_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new CanvasParticipant(update, null)).errorCode());
    }
}
