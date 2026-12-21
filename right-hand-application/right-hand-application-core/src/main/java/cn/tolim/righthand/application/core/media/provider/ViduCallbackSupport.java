package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.enums.DispatchMode;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ViduCallbackSupport {

    private ViduCallbackSupport() {}

    public static String resolveCallbackBaseUrl(AiModelConfigVo modelConfig) {
        if (!isCallbackEnabled(modelConfig)) {
            return null;
        }
        String modelUrl = readConfiguredCallbackBaseUrl(modelConfig.getScheduleStrategyJson());
        if (StrUtil.isNotBlank(modelUrl)) {
            return normalizeCallbackBaseUrl(modelUrl);
        }
        String providerUrl = readConfiguredCallbackBaseUrl(modelConfig.getProviderScheduleStrategyJson());
        return normalizeCallbackBaseUrl(providerUrl);
    }

    public static String resolveCallbackUrlForSubmission(AiModelConfigVo modelConfig) {
        if (!isCallbackDispatchEnabled(modelConfig)) {
            return null;
        }
        return resolveCallbackBaseUrl(modelConfig);
    }

    public static boolean isCallbackEnabled(AiModelConfigVo modelConfig) {
        if (modelConfig == null || !Boolean.TRUE.equals(modelConfig.getSupportsCallback())) {
            return false;
        }
        Boolean modelOverride = readSupportsCallback(modelConfig.getScheduleStrategyJson());
        return modelOverride == null || Boolean.TRUE.equals(modelOverride);
    }

    public static boolean isCallbackDispatchEnabled(AiModelConfigVo modelConfig) {
        if (!isCallbackEnabled(modelConfig)) {
            return false;
        }
        String dispatchMode = readDispatchMode(modelConfig.getScheduleStrategyJson());
        if (StrUtil.isBlank(dispatchMode)) {
            dispatchMode = readDispatchMode(modelConfig.getProviderScheduleStrategyJson());
        }
        return Objects.equals(
                DispatchMode.CALLBACK_FIRST.name(),
                StrUtil.trimToEmpty(dispatchMode).toUpperCase(Locale.ROOT));
    }

    public static boolean isValidCallbackBaseUrl(String callbackUrl) {
        if (StrUtil.isBlank(callbackUrl)) {
            return false;
        }
        try {
            URI uri = URI.create(callbackUrl.trim());
            String scheme = uri.getScheme();
            boolean http = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
            return http && StrUtil.isNotBlank(uri.getHost()) && uri.getUserInfo() == null && uri.getFragment() == null;
        } catch (Exception ex) {
            return false;
        }
    }

    private static String readConfiguredCallbackBaseUrl(String strategyJson) {
        if (StrUtil.isBlank(strategyJson)) {
            return null;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(strategyJson);
            return obj.getStr(ViduConstants.STRATEGY_KEY_CALLBACK_BASE_URL);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.media.provider.vidu_callback_support.1", e.getMessage()));
            return null;
        }
    }

    private static String normalizeCallbackBaseUrl(String callbackUrl) {
        if (StrUtil.isBlank(callbackUrl)) {
            return null;
        }
        if (!isValidCallbackBaseUrl(callbackUrl)) {
            log.warn(Messages.get("log.application_core.media.provider.vidu_callback_support.2"));
            return null;
        }
        return callbackUrl.trim();
    }

    private static Boolean readSupportsCallback(String strategyJson) {
        if (StrUtil.isBlank(strategyJson)) {
            return null;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(strategyJson);
            if (!obj.containsKey("supportsCallback")) {
                return null;
            }
            Object value = obj.get("supportsCallback");
            return value instanceof Boolean bool ? bool : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private static String readDispatchMode(String strategyJson) {
        if (StrUtil.isBlank(strategyJson)) {
            return null;
        }
        try {
            return JSONUtil.parseObj(strategyJson).getStr("dispatchMode");
        } catch (Exception ex) {
            return null;
        }
    }
}
