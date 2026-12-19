package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;

public interface AudioProviderClient {

    String protocol();

    default boolean supportsProtocol(String protocol) {
        return protocol != null && protocol().equalsIgnoreCase(protocol);
    }

    default boolean supportsModel(String modelName) {
        if (modelName == null || modelName.isBlank()) {
            return false;
        }
        String marker = protocol()
                .toLowerCase()
                .replace("-audio", "")
                .replace("_audio", "")
                .replace("-tts", "")
                .replace("_tts", "");
        return modelName.toLowerCase().contains(marker);
    }

    default boolean supportsProviderCode(String providerCode) {
        return false;
    }

    default void validate(AiModelConfigVo modelConfig, MediaAudioGenerateRequest request, boolean verifyMetadata) {}

    default boolean usesStructuredInput() {
        return false;
    }

    default boolean usesSynchronousExecution(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        return false;
    }

    ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaAudioGenerateRequest request);

    ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId);
}
