package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ScriptTypeEnum {
    PLOT("plot", "剧情演绎"),

    MONOLOGUE("monologue", "真人解说漫");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static ScriptTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (ScriptTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
