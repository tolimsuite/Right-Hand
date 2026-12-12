package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnapshotCadenceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private final SnapshotCadence cadence = new SnapshotCadence(Duration.ofMinutes(5));
    private final Id canvasId = Id.generate();

    @Test
    void capturesFirstSnapshotWhenContentChanged() {
        assertTrue(cadence.shouldCapture(true, 3, Optional.empty(), Optional.empty(), NOW));
    }

    @Test
    void skipsWhenContentUnchanged() {
        assertFalse(cadence.shouldCapture(false, 3, Optional.empty(), Optional.empty(), NOW));
    }

    @Test
    void throttlesCaptureInsideTheInterval() {
        assertFalse(cadence.shouldCapture(true, 4, Optional.of(snapshot(3)),
                Optional.of(NOW.minus(Duration.ofMinutes(4))), NOW));
    }

    @Test
    void capturesAtTheExactIntervalBoundary() {
        assertTrue(cadence.shouldCapture(true, 4, Optional.of(snapshot(3)),
                Optional.of(NOW.minus(Duration.ofMinutes(5))), NOW));
    }

    @Test
    void capturesWhenLatestSnapshotHoldsAnOlderVersion() {
        assertTrue(cadence.shouldCapture(true, 4, Optional.of(snapshot(2)),
                Optional.of(NOW.minus(Duration.ofMinutes(10))), NOW));
    }

    @Test
    void skipsWhenLatestSnapshotHoldsTheSnapshotVersion() {
        assertFalse(cadence.shouldCapture(true, 3, Optional.of(snapshot(3)),
                Optional.of(NOW.minus(Duration.ofMinutes(10))), NOW));
    }

    private Canvas snapshot(long version) {
        return new Canvas(canvasId, version, List.of(), List.of());
    }
}
