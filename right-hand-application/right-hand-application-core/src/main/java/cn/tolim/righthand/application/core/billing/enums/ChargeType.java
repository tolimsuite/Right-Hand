package cn.tolim.righthand.application.core.billing.enums;

import lombok.Getter;

@Getter
public enum ChargeType {
    TEXT("TEXT", "文本生成"),
    IMAGE("IMAGE", "图片生成"),
    VIDEO("VIDEO", "视频生成");

    private final String code;
    private final String desc;

    ChargeType(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
