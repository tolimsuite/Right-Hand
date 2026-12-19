package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ProjectTypeEnum {
    SERIES("series", "剧集"),

    MOVIE("movie", "电影");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static ProjectTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (ProjectTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
