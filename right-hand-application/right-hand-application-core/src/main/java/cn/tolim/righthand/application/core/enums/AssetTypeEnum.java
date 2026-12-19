package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AssetTypeEnum {
    STYLE("style", "风格"),

    SCENE("scene", "场景"),

    CHARACTER("character", "角色"),

    PROP("prop", "道具"),

    FILE("file", "文件"),

    POSE("pose", "姿势"),

    EFFECT("effect", "特效"),

    EXPRESSION("expression", "表情");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static AssetTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (AssetTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
