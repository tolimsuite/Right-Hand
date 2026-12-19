package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum CreationModeEnum {
    I2V("i2v", "图生视频"),

    MULTI("multi", "多参生视频"),

    PRO("pro", "专业版"),

    AUTO_GRID("auto_grid", "自动宫格模式");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public String getGroup() {
        switch (this) {
            case I2V:
            case MULTI:
                return "standard";
            case PRO:
            case AUTO_GRID:
                return "advanced";
            default:
                return null;
        }
    }

    public static boolean isCrossGroupSwitch(String oldMode, String newMode) {
        CreationModeEnum o = getByValue(oldMode);
        CreationModeEnum n = getByValue(newMode);
        if (o == null || n == null) {
            return false;
        }
        return !Objects.equals(o.getGroup(), n.getGroup());
    }

    public static CreationModeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (CreationModeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
