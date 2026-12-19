package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.constant.HttpConstants;

public final class ProviderAuthSupport {

    private ProviderAuthSupport() {}

    public static String buildBearerValue(String configuredPrefix, String apiKey) {
        String key = StrUtil.trimToEmpty(apiKey);
        String prefix = configuredPrefix == null ? HttpConstants.AUTH_BEARER_PREFIX : configuredPrefix;
        if ("Bearer".equalsIgnoreCase(prefix.trim())) {
            if (key.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
                return key;
            }
            return "Bearer " + key;
        }
        return prefix + key;
    }
}
