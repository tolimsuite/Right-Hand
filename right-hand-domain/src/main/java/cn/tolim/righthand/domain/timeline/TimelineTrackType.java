package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;

public enum TimelineTrackType {

    VIDEO("video"),
    AUDIO("audio"),
    SUBTITLE("subtitle");

    private final String wireValue;

    TimelineTrackType(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static TimelineTrackType fromWire(String wireValue) {
        for (TimelineTrackType type : values()) {
            if (type.wireValue.equals(wireValue)) {
                return type;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }
}
