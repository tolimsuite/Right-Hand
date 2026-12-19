package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;

public interface ImageProviderClient {

    enum InputDelivery {
        URL,
        MULTIPART,
        INLINE
    }

    default InputDelivery inputDelivery(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        return InputDelivery.URL;
    }

    String protocol();

    default boolean supportsProtocol(String protocol) {
        return protocol != null && protocol().equalsIgnoreCase(protocol);
    }

    default boolean supportsProviderCode(String providerCode) {
        return false;
    }

    default Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return null;
    }

    default boolean usesSynchronousExecution(AiModelConfigVo modelConfig) {
        return false;
    }

    default void validateRequest(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {}

    default void validateRequest(AiModelConfigVo modelConfig, MediaImageGenerateRequest request, boolean planned) {
        validateRequest(modelConfig, request);
    }

    ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request);

    ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId);
}
