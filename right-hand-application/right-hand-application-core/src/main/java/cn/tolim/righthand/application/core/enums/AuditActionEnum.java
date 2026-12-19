package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AuditActionEnum {
    SUBMIT(1, "提交审核"),

    PASS(2, "审核通过"),

    REJECT(3, "审核驳回"),

    FORCE_ONLINE(4, "作品发布"),

    FORCE_OFFLINE(5, "后台下架"),

    REVOKE(6, "审核回撤");

    @EnumValue
    private final Integer value;

    private final String desc;

    @JsonValue
    public Integer getValue() {
        return value;
    }

    public static AuditActionEnum getByValue(Integer value) {
        if (value == null) {
            return null;
        }
        for (AuditActionEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
