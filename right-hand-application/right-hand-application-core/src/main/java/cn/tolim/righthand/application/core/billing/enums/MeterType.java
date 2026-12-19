package cn.tolim.righthand.application.core.billing.enums;

public enum MeterType {
    TOKEN,

    PER_IMAGE,

    PER_SECOND,

    PER_MINUTE,

    PER_CREDIT,

    SKU_PACKAGE,

    PER_CHAR;

    public static MeterType of(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
