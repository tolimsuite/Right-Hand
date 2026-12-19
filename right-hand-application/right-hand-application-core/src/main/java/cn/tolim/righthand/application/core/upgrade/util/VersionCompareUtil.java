package cn.tolim.righthand.application.core.upgrade.util;

import cn.hutool.core.util.StrUtil;

public final class VersionCompareUtil {

    private VersionCompareUtil() {}

    public static boolean isNewer(String remote, String current) {
        if (StrUtil.isBlank(remote) || StrUtil.isBlank(current)) {
            return false;
        }
        return compare(normalize(remote), normalize(current)) > 0;
    }

    public static boolean isAtLeast(String current, String minimum) {
        if (StrUtil.isBlank(current) || StrUtil.isBlank(minimum)) {
            return false;
        }
        return compare(normalize(current), normalize(minimum)) >= 0;
    }

    private static String normalize(String version) {
        String trimmed = version.trim();
        if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            return trimmed.substring(1);
        }
        return trimmed;
    }

    private static int compare(String left, String right) {
        String[] leftParts = left.split("-", 2);
        String[] rightParts = right.split("-", 2);
        int mainCompare = compareDotted(leftParts[0], rightParts[0]);
        if (mainCompare != 0) {
            return mainCompare;
        }
        boolean leftPre = leftParts.length > 1;
        boolean rightPre = rightParts.length > 1;
        if (leftPre && !rightPre) {
            return -1;
        }
        if (!leftPre && rightPre) {
            return 1;
        }
        if (!leftPre) {
            return 0;
        }
        return compareDotted(leftParts[1], rightParts[1]);
    }

    private static int compareDotted(String left, String right) {
        String[] leftSegments = left.split("\\.");
        String[] rightSegments = right.split("\\.");
        int max = Math.max(leftSegments.length, rightSegments.length);
        for (int i = 0; i < max; i++) {
            String x = i < leftSegments.length ? leftSegments[i] : "";
            String y = i < rightSegments.length ? rightSegments[i] : "";
            boolean xNumeric = isNumeric(x);
            boolean yNumeric = isNumeric(y);
            int result;
            if (xNumeric && yNumeric) {
                result = Long.compare(Long.parseLong(x), Long.parseLong(y));
            } else if (xNumeric) {
                result = 1;
            } else if (yNumeric) {
                result = -1;
            } else {
                result = x.compareTo(y);
            }
            if (result != 0) {
                return result;
            }
        }
        return 0;
    }

    private static boolean isNumeric(String value) {
        if (StrUtil.isBlank(value) || value.length() > 18) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
