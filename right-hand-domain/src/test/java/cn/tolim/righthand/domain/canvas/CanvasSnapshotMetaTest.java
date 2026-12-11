package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasSnapshotMetaTest {

    @Test
    void carriesSnapshotIdentityAndTime() {
        Id canvasId = Id.generate();
        Instant takenAt = Instant.parse("2026-01-02T03:04:05Z");

        CanvasSnapshotMeta meta = new CanvasSnapshotMeta(canvasId, 12, takenAt);

        assertEquals(canvasId, meta.canvasId());
        assertEquals(12, meta.version());
        assertEquals(takenAt, meta.takenAt());
        assertEquals(new CanvasSnapshotMeta(canvasId, 12, takenAt), meta);
        assertEquals(new CanvasSnapshotMeta(canvasId, 12, takenAt).hashCode(), meta.hashCode());
        assertNotEquals(new CanvasSnapshotMeta(canvasId, 13, takenAt), meta);
    }

    @Test
    void rejectsMissingCanvas() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasSnapshotMeta(null, 1, Instant.now())).errorCode());
    }

    @Test
    void rejectsNegativeVersion() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasSnapshotMeta(Id.generate(), -1, Instant.now())).errorCode());
    }

    @Test
    void rejectsMissingTakenAt() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasSnapshotMeta(Id.generate(), 1, null)).errorCode());
    }
}
