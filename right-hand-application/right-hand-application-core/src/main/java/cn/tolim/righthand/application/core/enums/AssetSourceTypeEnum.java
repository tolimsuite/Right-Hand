package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AssetSourceTypeEnum {
    MANUAL(1, "手动填写"),

    SINGLE_EXTRACT(2, "单集提取"),

    GLOBAL_EXTRACT(3, "全集全局提取");

    @EnumValue
    private final Integer value;

    private final String desc;

    @JsonValue
    public Integer getValue() {
        return value;
    }

    public static AssetSourceTypeEnum getByValue(Integer value) {
        if (value == null) {
            return null;
        }
        for (AssetSourceTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
