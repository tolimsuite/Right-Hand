package cn.tolim.righthand.application.core.billing.enums;

import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class BillingConstants {

    public static final int ACCOUNT_AMOUNT_SCALE = 4;

    private BillingConstants() {}

    public static final String MODE_FIXED = "FIXED";
    public static final String MODE_SKU = "SKU";

    public static final String MATCH_STRATEGY_FIRST_HIT = "FIRST_HIT";

    public static final String MODEL_PRICE_MULTIPLIER_CATEGORY = "media";

    public static final String MODEL_PRICE_MULTIPLIER_KEY = "ai_billing_global_multiplier";

    public static final long MODEL_PRICE_MULTIPLIER_CACHE_TTL_MS = 5000L;

    public static final BigDecimal DEFAULT_MODEL_PRICE_MULTIPLIER = new BigDecimal("100");

    public static BigDecimal normalizeAccountAmount(BigDecimal amount) {
        return amount == null ? null : amount.setScale(ACCOUNT_AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    public static final int DEFAULT_CHAR_TO_TOKEN_RATIO = 2;

    public static final int CHAR_TO_TOKEN_NUMERATOR = 4;
    public static final int CHAR_TO_TOKEN_DENOMINATOR = 5;

    public static int charsToTokens(int chars) {
        if (chars <= 0) {
            return 0;
        }
        return (int) Math.ceil((double) chars * CHAR_TO_TOKEN_NUMERATOR / CHAR_TO_TOKEN_DENOMINATOR);
    }

    public static final int DEFAULT_ESTIMATED_OUTPUT_CHARS = 2000;

    private static final java.util.Set<String> FLASH_RATIOS = java.util.Set.of(
            "1:1", "1:4", "1:8", "2:3", "3:2", "3:4", "4:1", "4:3", "4:5", "5:4", "8:1", "9:16", "16:9", "21:9");
    private static final java.util.Set<String> PRO_RATIOS =
            java.util.Set.of("1:1", "2:3", "3:2", "3:4", "4:3", "4:5", "5:4", "9:16", "16:9", "21:9");

    public static int geminiImageOutputTokens(String modelCode, String resolution, String aspectRatio) {
        boolean isPro = modelCode != null && modelCode.toLowerCase().contains("pro");
        String res = (resolution == null || resolution.isBlank())
                ? "2K"
                : resolution.trim().toUpperCase();
        String ratio = (aspectRatio == null || aspectRatio.isBlank()) ? "1:1" : aspectRatio.trim();

        java.util.Set<String> supported = isPro ? PRO_RATIOS : FLASH_RATIOS;
        if (!supported.contains(ratio)) {
            ratio = "1:1";
        }

        if (isPro) {
            return proTokens(res, ratio);
        } else {
            return flashTokens(res, ratio);
        }
    }

    private static int flashTokens(String res, String ratio) {
        return switch (res) {
            case "512" -> 747;
            case "1K" -> 1120;
            case "2K" -> 1680;
            case "4K" -> 2520;
            default -> 1680;
        };
    }

    private static int proTokens(String res, String ratio) {
        return switch (res) {
            case "1K" -> 1120;
            case "2K" -> 1120;
            case "4K" -> 2000;
            default -> 1120;
        };
    }

    public static final int GPT_IMAGE2_INPUT_TOKENS_PER_REF_IMAGE = 1800;

    public static int gptImage2OutputTokens(String quality, String orientation) {
        String q =
                (quality == null || quality.isBlank()) ? "high" : quality.trim().toLowerCase();
        if ("auto".equals(q)) {
            q = "high";
        }
        String o = (orientation == null || orientation.isBlank())
                ? "square"
                : orientation.trim().toLowerCase();
        boolean square = "square".equals(o);
        return switch (q) {
            case "low" -> square ? 200 : 170;
            case "medium" -> square ? 1800 : 1400;
            case "high" -> square ? 7100 : 5500;
            default -> square ? 7100 : 5500;
        };
    }

    public static int gptImage26OutputTokens(String quality, int width, int height) {
        if (width <= 0 || height <= 0 || width > 3840 || height > 3840 || (long) width * height > 8_294_400L) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.billing.enums.billing_constants.1"));
        }
        String tier = quality == null ? "max" : quality.trim().toLowerCase(java.util.Locale.ROOT);
        int longestGrid = switch (tier) {
            case "low" -> 16;
            case "medium" -> 24;
            case "high" -> 48;
            case "xhigh" -> 64;
            default -> 96;
        };
        double ratio = (double) Math.max(width, height) / Math.min(width, height);
        long shortestGrid = (long) Math.rint(longestGrid / ratio);
        double base = Math.ceil(longestGrid * shortestGrid * (2_000_000D + (long) width * height) / 4_000_000D);
        double factor = "low".equals(tier) ? 4.2D : "medium".equals(tier) ? 3.3D : 1D;
        return Math.toIntExact(Math.round(base * factor));
    }

    public static final String SETTLE_DIRECT = "DIRECT_SETTLE";
    public static final String SETTLE_REFUND_ONLY = "REFUND_ONLY";

    public static final String USAGE_PROVIDER = "PROVIDER_USAGE";
    public static final String USAGE_ESTIMATE = "ESTIMATE";
}
