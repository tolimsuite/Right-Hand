package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.validation.Validate;

public record CanvasSnapshot(Canvas canvas, CanvasDocument document) {

    public CanvasSnapshot {
        Validate.notNull(canvas, "canvas");
        // Snapshots captured before the document column existed carry no document and fall back to the live one.
    }
}
