package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AudioSourceEnum {
    AI_TTS(1, "AI文字配音"),

    USER_UPLOAD(2, "用户上传");

    @EnumValue
    private final Integer value;

    private final String desc;

    @JsonValue
    public Integer getValue() {
        return value;
    }

    public static AudioSourceEnum getByValue(Integer value) {
        if (value == null) {
            return null;
        }
        for (AudioSourceEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
