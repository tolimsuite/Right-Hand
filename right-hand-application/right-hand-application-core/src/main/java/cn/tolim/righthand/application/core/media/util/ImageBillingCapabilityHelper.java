package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;
import java.util.Locale;

public final class ImageBillingCapabilityHelper {

    public static final int MIN_OUTPUT_COUNT = 1;

    public static final int GLOBAL_MAX_OUTPUT_COUNT = 15;

    private ImageBillingCapabilityHelper() {}

    public static int resolveMaxOutputCount(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            return GLOBAL_MAX_OUTPUT_COUNT;
        }
        String code = modelCode.toLowerCase(Locale.ROOT);
        if (code.startsWith("td_")) {
            return GLOBAL_MAX_OUTPUT_COUNT;
        }
        if (code.equals("jimeng-image-ultra")) {
            return 1;
        }
        if (code.equals("jimeng-image-3.1")) {
            return 1;
        }
        if (code.equals("jimeng-image-4.0")) {
            return 9;
        }
        if (code.equals("jimeng-image-4.6")) {
            return 6;
        }
        if (code.startsWith("seedream") || code.contains("seedream")) {
            return 4;
        }
        if (code.startsWith("qwen-image") || code.startsWith("wan")) {
            return 4;
        }
        return GLOBAL_MAX_OUTPUT_COUNT;
    }

    public static int resolveEffectiveMaxOutputCount(String modelCode, Integer configuredMaxOutputCount) {
        if (configuredMaxOutputCount != null && configuredMaxOutputCount > 0) {
            return configuredMaxOutputCount;
        }
        int fallback = resolveMaxOutputCount(modelCode);
        return fallback > 0 ? fallback : GLOBAL_MAX_OUTPUT_COUNT;
    }

    public static int normalizeExpectedCount(String modelCode, Integer expectedCount) {
        return normalizeExpectedCount(modelCode, expectedCount, null);
    }

    public static int normalizeExpectedCount(
            String modelCode, Integer expectedCount, Integer configuredMaxOutputCount) {
        int max = resolveEffectiveMaxOutputCount(modelCode, configuredMaxOutputCount);
        int raw = expectedCount == null ? MIN_OUTPUT_COUNT : expectedCount;
        if (raw < MIN_OUTPUT_COUNT) {
            raw = MIN_OUTPUT_COUNT;
        }
        if (raw > max) {
            raw = max;
        }
        return raw;
    }
}
