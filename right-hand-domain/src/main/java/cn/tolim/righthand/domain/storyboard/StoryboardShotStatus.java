package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;

public enum StoryboardShotStatus {

    DRAFT("draft"),
    READY("ready"),
    FAILED("failed");

    private final String wireValue;

    StoryboardShotStatus(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static StoryboardShotStatus fromWire(String wireValue) {
        for (StoryboardShotStatus status : values()) {
            if (status.wireValue.equals(wireValue)) {
                return status;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, wireValue);
    }
}
