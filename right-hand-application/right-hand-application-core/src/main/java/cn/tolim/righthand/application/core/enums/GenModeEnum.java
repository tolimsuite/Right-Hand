package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum GenModeEnum {
    ECONOMY("economy", "经济模式"),

    PERFORMANCE("performance", "性能模式");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static GenModeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (GenModeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
