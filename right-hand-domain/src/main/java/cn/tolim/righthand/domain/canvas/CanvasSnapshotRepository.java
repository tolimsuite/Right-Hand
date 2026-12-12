package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CanvasSnapshotRepository {

    // Bounded history: save-time pruning keeps only the newest snapshots of a canvas.
    int HISTORY_LIMIT = 200;

    void save(Canvas canvas, CanvasDocument document, Instant takenAt);

    List<Canvas> recent(Id canvasId, int limit);

    Optional<Instant> latestTakenAt(Id canvasId);

    Optional<CanvasSnapshot> findByVersion(Id canvasId, long version);

    List<CanvasSnapshotMeta> list(Id canvasId, int limit);

    void prune(Id canvasId, int keep);
}
