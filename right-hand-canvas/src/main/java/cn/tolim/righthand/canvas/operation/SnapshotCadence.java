// Ported from open-ai-canvas (MIT), backend/internal/canvas/canvas_history.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

final class SnapshotCadence {

    static final Duration DEFAULT_INTERVAL = Duration.ofMinutes(5);

    private final Duration interval;

    SnapshotCadence(Duration interval) {
        Validate.notNull(interval, "interval");
        Validate.isTrue(!interval.isZero() && !interval.isNegative(),
                CommunalErrorCode.INVALID_ARGUMENT, "interval");
        this.interval = interval;
    }

    boolean shouldCapture(boolean contentChanged, long snapshotVersion, Optional<Canvas> latestSnapshot,
                          Optional<Instant> latestTakenAt, Instant now) {
        if (!contentChanged) {
            return false;
        }
        if (latestTakenAt.isPresent() && latestTakenAt.get().isAfter(now.minus(interval))) {
            return false;
        }
        return latestSnapshot.isEmpty() || latestSnapshot.get().version() != snapshotVersion;
    }
}
