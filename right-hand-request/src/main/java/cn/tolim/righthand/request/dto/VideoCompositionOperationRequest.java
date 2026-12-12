package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import com.fasterxml.jackson.annotation.JsonCreator;

public enum VideoCompositionOperationRequest {

    CONCAT,
    TRIM,
    FRAME;

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static VideoCompositionOperationRequest fromWire(String wireValue) {
        for (VideoCompositionOperationRequest operation : values()) {
            if (operation.name().equalsIgnoreCase(wireValue)) {
                return operation;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }
}
