package cn.tolim.righthand.application.core.billing.enums;

import lombok.Getter;

@Getter
public enum SettleMode {
    DIRECT_SETTLE("DIRECT_SETTLE", "直接结算"),

    REFUND_ONLY("REFUND_ONLY", "差额退款");

    private final String code;
    private final String desc;

    SettleMode(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
