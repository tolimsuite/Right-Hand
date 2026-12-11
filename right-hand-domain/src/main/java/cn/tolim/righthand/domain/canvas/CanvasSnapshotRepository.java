package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CanvasSnapshotRepository {

    void save(Canvas canvas, Instant takenAt);

    List<Canvas> recent(Id canvasId, int limit);

    Optional<Instant> latestTakenAt(Id canvasId);
}
