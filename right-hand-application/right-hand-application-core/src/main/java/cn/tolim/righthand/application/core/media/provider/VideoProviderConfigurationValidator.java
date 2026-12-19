package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;

public final class VideoProviderConfigurationValidator {
    private VideoProviderConfigurationValidator() {}

    public static void validate(AiModelConfigVo config) {
        if (config == null) return;
        String provider = StrUtil.trimToEmpty(config.getProviderCode());
        if (("vidu".equalsIgnoreCase(provider) || "agnes".equalsIgnoreCase(provider))
                && StrUtil.isBlank(config.getApiKey())) {
            throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject("视频服务未配置密钥，请联系管理员配置服务商");
        }
    }
}
