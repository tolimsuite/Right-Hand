package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum GenResultTargetEnum {
    ASSET("asset", "资产表"),

    GEN_RECORD("gen_record", "抽卡记录表");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static GenResultTargetEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (GenResultTargetEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
