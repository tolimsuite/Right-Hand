package cn.tolim.righthand.application.core.storyboard.video;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;

public interface VideoReferenceStrategy {
    default boolean supportsProviderCode(String providerCode) {
        return false;
    }

    default boolean supportsModelConfig(AiModelConfigVo modelConfig) {
        return modelConfig != null && supportsProviderCode(modelConfig.getProviderCode());
    }

    default boolean isDefault() {
        return false;
    }

    VideoReferencePlan assemble(VideoReferenceContext ctx);

    default boolean supportsMultiImage(AiModelConfigVo modelConfig) {
        return modelConfig != null && Boolean.TRUE.equals(modelConfig.getSupportsMultiImageInput());
    }
}
