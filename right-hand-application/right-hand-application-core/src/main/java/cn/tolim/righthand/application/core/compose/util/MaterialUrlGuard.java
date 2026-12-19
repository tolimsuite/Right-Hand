package cn.tolim.righthand.application.core.compose.util;

import cn.hutool.core.util.StrUtil;
import java.util.regex.Pattern;

public final class MaterialUrlGuard {

    private static final Pattern LOCAL_SCHEME_PATTERN = Pattern.compile("(?i)(^|/)(blob|data):");

    private MaterialUrlGuard() {}

    public static boolean isForbidden(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        String lower = url.trim().toLowerCase();
        if (LOCAL_SCHEME_PATTERN.matcher(lower).find()) {
            return true;
        }
        int firstScheme = lower.indexOf("://");
        if (firstScheme < 0) {
            return false;
        }
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return true;
        }
        return lower.indexOf("://", firstScheme + 3) >= 0;
    }
}
