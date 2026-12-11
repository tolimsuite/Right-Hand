package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;

public enum VoiceProfileStatus {

    READY("READY"),
    PENDING("PENDING"),
    DISABLED("DISABLED");

    private final String wireValue;

    VoiceProfileStatus(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static VoiceProfileStatus fromWire(String wireValue) {
        for (VoiceProfileStatus status : values()) {
            if (status.wireValue.equals(wireValue)) {
                return status;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }
}
