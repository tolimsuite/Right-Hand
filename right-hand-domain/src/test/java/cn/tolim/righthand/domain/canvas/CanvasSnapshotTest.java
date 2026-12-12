package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasSnapshotTest {

    private final Id canvasId = Id.generate();

    @Test
    void carriesTheCanvasAndItsDocument() {
        Canvas canvas = new Canvas(canvasId, 4, List.of(), List.of());
        CanvasDocument document = new CanvasDocument("Board", Map.of("x", 1, "y", 2, "zoom", 3));

        CanvasSnapshot snapshot = new CanvasSnapshot(canvas, document);

        assertEquals(canvas, snapshot.canvas());
        assertEquals(document, snapshot.document());
        assertEquals(new CanvasSnapshot(canvas, document), snapshot);
        assertEquals(new CanvasSnapshot(canvas, document).hashCode(), snapshot.hashCode());
    }

    @Test
    void allowsLegacySnapshotsWithoutADocument() {
        CanvasSnapshot snapshot = new CanvasSnapshot(new Canvas(canvasId, 4, List.of(), List.of()), null);

        assertNull(snapshot.document());
    }

    @Test
    void rejectsAMissingCanvas() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new CanvasSnapshot(null, CanvasDocument.empty()))
                        .errorCode());
    }
}
