package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum GenTypeEnum {
    IMAGE("image", "单图"),

    GRID("grid", "九宫格"),

    I2V("i2v", "图生视频"),

    MULTI("multi", "多参视频"),

    EDGE("edge", "首尾视频"),

    UPLOAD_VIDEO("upload_video", "上传视频"),

    COMPOSE("compose", "配音合成视频");

    @EnumValue
    private final String value;

    private final String desc;

    private static final List<String> ORIGINAL_VIDEO_VALUES = Collections.unmodifiableList(
            Arrays.asList(I2V.getValue(), MULTI.getValue(), EDGE.getValue(), UPLOAD_VIDEO.getValue()));

    private static final List<String> COMPOSE_VIDEO_VALUES = Collections.singletonList(COMPOSE.getValue());

    @JsonValue
    public String getValue() {
        return value;
    }

    public static List<String> originalVideoValues() {
        return ORIGINAL_VIDEO_VALUES;
    }

    public static List<String> composeVideoValues() {
        return COMPOSE_VIDEO_VALUES;
    }

    public static GenTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (GenTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
