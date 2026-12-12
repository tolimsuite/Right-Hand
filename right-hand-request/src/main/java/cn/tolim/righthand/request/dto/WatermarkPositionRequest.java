package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.media.WatermarkPosition;
import com.fasterxml.jackson.annotation.JsonCreator;

public enum WatermarkPositionRequest {

    TOP_LEFT(WatermarkPosition.TOP_LEFT),
    TOP_RIGHT(WatermarkPosition.TOP_RIGHT),
    BOTTOM_LEFT(WatermarkPosition.BOTTOM_LEFT),
    BOTTOM_RIGHT(WatermarkPosition.BOTTOM_RIGHT),
    CENTER(WatermarkPosition.CENTER);

    private final WatermarkPosition position;

    WatermarkPositionRequest(WatermarkPosition position) {
        this.position = position;
    }

    public WatermarkPosition position() {
        return position;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static WatermarkPositionRequest fromWire(String wireValue) {
        return switch (WatermarkPosition.fromWire(wireValue)) {
            case TOP_LEFT -> TOP_LEFT;
            case TOP_RIGHT -> TOP_RIGHT;
            case BOTTOM_LEFT -> BOTTOM_LEFT;
            case BOTTOM_RIGHT -> BOTTOM_RIGHT;
            case CENTER -> CENTER;
        };
    }
}
