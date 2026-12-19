package cn.tolim.righthand.application.core.platform.domain.model;

import java.util.Locale;

public final class ModelInvocationModes {
    public static final String DIRECT = "DIRECT";
    public static final String HEART = "HEART";

    private ModelInvocationModes() {}

    public static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isHeart(String value) {
        return HEART.equals(normalize(value));
    }
}
