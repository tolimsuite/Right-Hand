package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record CanvasSnapshotMeta(Id canvasId, long version, Instant takenAt) {

    public CanvasSnapshotMeta {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(version, "version", 0, Long.MAX_VALUE);
        Validate.notNull(takenAt, "takenAt");
    }
}
