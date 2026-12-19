package cn.tolim.righthand.application.core.enums;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum StoryboardShotDensityEnum {
    LITE("精简模式", "节奏紧凑、信息密度高"),

    STANDARD("标准模式", "默认拆分粒度"),

    DETAILED("细拆模式", "重点戏份、情绪高潮、慢节奏");

    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static StoryboardShotDensityEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (StoryboardShotDensityEnum e : values()) {
            if (e.value.equals(value)) {
                return e;
            }
        }
        return null;
    }

    public static StoryboardShotDensityEnum defaultMode() {
        return STANDARD;
    }
}
