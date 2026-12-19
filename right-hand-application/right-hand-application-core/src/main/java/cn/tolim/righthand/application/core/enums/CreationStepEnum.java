package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum CreationStepEnum {
    SERIES_DEFAULT(-1, "剧集默认"),

    GLOBAL_SETTING(1, "项目配置"),

    SCRIPT(2, "剧本创作"),

    ASSET(3, "素材准备"),

    STORYBOARD(4, "分镜设计"),

    VIDEO(5, "视频生成"),

    AUDIO(6, "音画同步"),

    PREVIEW(7, "成品预览");

    @EnumValue
    private final Integer value;

    private final String desc;

    @JsonValue
    public Integer getValue() {
        return value;
    }

    public static CreationStepEnum getByValue(Integer value) {
        if (value == null) {
            return null;
        }
        for (CreationStepEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }

    public static boolean isValidStep(Integer value) {
        return value != null && value >= 1 && value <= 7;
    }
}
