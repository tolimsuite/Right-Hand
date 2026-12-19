package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum PromptTypeEnum {
    STYLE("style", "视频风格"),

    CAMERA("camera", "镜头语言"),

    SUBJECT("subject", "主体描述");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static PromptTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (PromptTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
