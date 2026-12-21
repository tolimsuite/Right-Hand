package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.support.i18n.Messages;

public final class VideoProviderConfigurationValidator {
    private VideoProviderConfigurationValidator() {}

    public static void validate(AiModelConfigVo config) {
        if (config == null) return;
        String provider = StrUtil.trimToEmpty(config.getProviderCode());
        if (("vidu".equalsIgnoreCase(provider) || "agnes".equalsIgnoreCase(provider))
                && StrUtil.isBlank(config.getApiKey())) {
            throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(
                    Messages.get("error.application_core.media.provider.video_provider_configuration_validator.1"));
        }
    }
}
