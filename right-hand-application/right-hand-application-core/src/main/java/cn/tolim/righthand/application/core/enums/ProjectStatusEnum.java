package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ProjectStatusEnum {
    DRAFT(0, "草稿"),

    PROCESSING(1, "制作中"),

    FINISHED_UNSUBMITTED(2, "完成未提交"),

    AUDITING(3, "审核中"),

    AUDIT_PASSED(4, "审核通过"),

    AUDIT_FAILED(5, "审核失败");

    @EnumValue
    private final Integer value;

    private final String desc;

    @JsonValue
    public Integer getValue() {
        return value;
    }

    public static ProjectStatusEnum getByValue(Integer value) {
        if (value == null) {
            return null;
        }
        for (ProjectStatusEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
