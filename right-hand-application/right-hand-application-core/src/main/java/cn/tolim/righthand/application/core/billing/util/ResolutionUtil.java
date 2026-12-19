package cn.tolim.righthand.application.core.billing.util;

public final class ResolutionUtil {

    private ResolutionUtil() {}

    private static final int THRESHOLD_4K = 3840;
    private static final int THRESHOLD_2K = 2048;
    private static final int THRESHOLD_1K = 1024;

    public static String parseResolution(String size) {
        if (size == null || size.isBlank()) {
            return "1K";
        }
        String normalized = size.toLowerCase().replace('x', '*').replace('×', '*');
        String[] parts = normalized.split("\\*");
        if (parts.length < 2) {
            return "1K";
        }
        try {
            int w = Integer.parseInt(parts[0].trim());
            int h = Integer.parseInt(parts[1].trim());
            int maxDim = Math.max(w, h);
            if (maxDim >= THRESHOLD_4K) {
                return "4K";
            }
            if (maxDim >= THRESHOLD_2K) {
                return "2K";
            }
            if (maxDim >= THRESHOLD_1K) {
                return "1K";
            }
            return "SD";
        } catch (NumberFormatException e) {
            return "1K";
        }
    }

    public static String parseTier(String size) {
        if (size == null || size.isBlank()) {
            return null;
        }
        String value = size.trim();
        if (value.contains("*") || value.toLowerCase().contains("x") || value.contains(":")) {
            return null;
        }
        if (value.matches("(?i)\\d{3,4}p")) {
            return value.substring(0, value.length() - 1) + "p";
        }
        if (value.matches("(?i)\\d{1,2}k")) {
            return value.substring(0, value.length() - 1) + "K";
        }
        return null;
    }

    public static String parseRatio(String size) {
        if (size == null || size.isBlank()) {
            return null;
        }
        String normalized = size.toLowerCase().replace('x', '*').replace('×', '*');
        String[] parts = normalized.split("\\*");
        if (parts.length < 2) {
            return null;
        }
        try {
            int w = Integer.parseInt(parts[0].trim());
            int h = Integer.parseInt(parts[1].trim());
            int gcd = gcd(w, h);
            return (w / gcd) + ":" + (h / gcd);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String inferVideoResolution(String aspectRatio) {
        return "720p";
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }
}
