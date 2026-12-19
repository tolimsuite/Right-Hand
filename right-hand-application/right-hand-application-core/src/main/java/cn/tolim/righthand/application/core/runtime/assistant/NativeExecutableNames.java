package cn.tolim.righthand.application.core.runtime.assistant;

import java.util.Locale;

final class NativeExecutableNames {
    static final String VERSION = "descriptive-executable-names/v1";

    private NativeExecutableNames() {}

    static String name(String action, String code, String step, String legacy, boolean descriptive) {
        if (!descriptive) return legacy;
        String prefix = "SKILL".equals(action) ? "skill_" : "tool_";
        if (legacy == null || !legacy.matches(prefix + "[a-f0-9]{32}"))
            throw new IllegalArgumentException("Invalid executable binding digest");
        return prefix + label(code, 14, true) + "_" + label(step, 64 - prefix.length() - 48, false) + "_"
                + legacy.substring(prefix.length());
    }

    private static String label(String value, int limit, boolean tail) {
        String text = value == null
                ? "step"
                : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (text.isEmpty()) text = "step";
        if (text.length() <= limit) return text;
        return tail ? text.substring(text.length() - limit) : text.substring(0, limit);
    }
}
