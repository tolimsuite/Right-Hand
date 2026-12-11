package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public record CanvasCursor(double x, double y) {

    public CanvasCursor {
        Validate.isTrue(Double.isFinite(x), CommunalErrorCode.INVALID_ARGUMENT, "cursorX");
        Validate.isTrue(Double.isFinite(y), CommunalErrorCode.INVALID_ARGUMENT, "cursorY");
    }
}
