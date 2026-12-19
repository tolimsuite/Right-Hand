package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ScriptStatusEnum {
    DRAFT(0, "草稿"),

    IN_USE(1, "使用"),

    HISTORY(2, "历史版本");

    @EnumValue
    private final Integer value;

    private final String desc;

    @JsonValue
    public Integer getValue() {
        return value;
    }

    public static ScriptStatusEnum getByValue(Integer value) {
        if (value == null) {
            return null;
        }
        for (ScriptStatusEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
