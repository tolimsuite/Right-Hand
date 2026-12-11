package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;

public enum CanvasCommentStatus {

    OPEN("open"),
    RESOLVED("resolved");

    private final String wireValue;

    CanvasCommentStatus(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static CanvasCommentStatus fromWire(String wireValue) {
        for (CanvasCommentStatus status : values()) {
            if (status.wireValue.equals(wireValue)) {
                return status;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }
}
