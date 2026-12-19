package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum VideoStyleTypeEnum {
    CUSTOM("custom", "自定义"),

    AI_GEN("ai_gen", "AI生成"),

    OFFICIAL("official", "官方预设");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static VideoStyleTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (VideoStyleTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
