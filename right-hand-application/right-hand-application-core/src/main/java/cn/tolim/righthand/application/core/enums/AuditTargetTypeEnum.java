package cn.tolim.righthand.application.core.enums;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AuditTargetTypeEnum {
    PROJECT("project", "项目"),

    EPISODE("episode", "剧集");

    @JsonValue
    private final String value;

    private final String desc;

    public static AuditTargetTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (AuditTargetTypeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
