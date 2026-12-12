// Ported from open-ai-canvas (MIT), backend/internal/canvas/canvas_history.go
package cn.tolim.righthand.canvas.snapshot;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotMeta;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;

import java.time.Instant;
import java.util.List;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class CanvasRestoreService {

    private static final int MAX_HISTORY_LIMIT = 100;

    private final CanvasRepository canvasRepository;
    private final CanvasSnapshotRepository snapshotRepository;

    public CanvasRestoreService(CanvasRepository canvasRepository, CanvasSnapshotRepository snapshotRepository) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.snapshotRepository = Validate.notNull(snapshotRepository, "snapshotRepository");
    }

    public CanvasHistory history(Id canvasId, int limit) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, MAX_HISTORY_LIMIT);
        Canvas current = requireCanvas(canvasId);
        return new CanvasHistory(canvasId, current.version(), snapshotRepository.list(canvasId, limit));
    }

    public Canvas restore(Id canvasId, long version) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(version, "version", 0, Long.MAX_VALUE);
        Canvas current = requireCanvas(canvasId);
        Instant now = Instant.now();
        snapshotRepository.save(current, now);
        snapshotRepository.prune(canvasId, CanvasSnapshotRepository.HISTORY_LIMIT);
        Canvas snapshot = snapshotRepository.findByVersion(canvasId, version)
                .orElseThrow(() -> new BizException(CanvasErrorCode.SNAPSHOT_NOT_FOUND, canvasId.value(), version));
        Canvas restored = new Canvas(canvasId, current.version() + 1, snapshot.nodes(), snapshot.edges());
        canvasRepository.save(restored, current.version());
        return restored;
    }

    private Canvas requireCanvas(Id canvasId) {
        return canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
    }

    public record CanvasHistory(Id canvasId, long currentVersion, List<CanvasSnapshotMeta> snapshots) {

        public CanvasHistory {
            Validate.notNull(canvasId, "canvasId");
            Validate.range(currentVersion, "currentVersion", 0, Long.MAX_VALUE);
            snapshots = List.copyOf(Validate.notNull(snapshots, "snapshots"));
        }
    }
}
