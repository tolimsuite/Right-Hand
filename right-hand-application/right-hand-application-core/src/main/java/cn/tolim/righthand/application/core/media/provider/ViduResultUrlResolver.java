package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import com.fasterxml.jackson.databind.JsonNode;

public final class ViduResultUrlResolver {

    private ViduResultUrlResolver() {}

    public static String resolve(JsonNode root) {
        String resultUrl = ProviderResponseHelper.readText(
                root, ViduConstants.JSON_PATH_CREATIONS_0_URL, ViduConstants.JSON_PATH_DATA_CREATIONS_0_URL);
        return ViduCallbackSupport.isValidCallbackBaseUrl(resultUrl) ? resultUrl : null;
    }

    public static String resolveReadyStatus(String normalizedStatus, String resultUrl) {
        if (ViduConstants.TASK_STATUS_SUCCEEDED.equals(normalizedStatus) && StrUtil.isBlank(resultUrl)) {
            return ViduConstants.TASK_STATUS_PROCESSING;
        }
        return normalizedStatus;
    }
}
