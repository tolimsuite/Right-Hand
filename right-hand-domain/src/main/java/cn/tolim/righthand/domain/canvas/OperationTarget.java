package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record OperationTarget(Id canvasId, Id elementId) {

    public OperationTarget {
        Validate.notNull(canvasId, "canvasId");
    }
}
