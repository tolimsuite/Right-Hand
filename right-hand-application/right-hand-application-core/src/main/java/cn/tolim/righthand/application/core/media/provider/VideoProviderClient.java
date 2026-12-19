package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;

public interface VideoProviderClient {

    String protocol();

    default boolean supportsProtocol(String protocol) {
        return protocol != null && protocol().equalsIgnoreCase(protocol);
    }

    default boolean supportsProviderCode(String providerCode) {
        return false;
    }

    default boolean supportsReferenceAudioInput() {
        return false;
    }

    default Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return null;
    }

    default Integer fallbackMaxReferenceVideos(AiModelConfigVo modelConfig) {
        return null;
    }

    default void prepareSubmitRequest(
            AiModelConfigVo modelConfig,
            MediaVideoGenerateRequest request,
            Long mediaTaskId,
            String submissionTraceId) {}

    default boolean requiresVerifiedMetadataForQuote() {
        return false;
    }

    default boolean hasTrustedMetadataForQuote(MediaVideoGenerateRequest request) {
        if (request == null
                || request.getResolvedReferenceVideos() == null
                || request.getResolvedReferenceVideos().isEmpty()) return true;
        return request.getResolvedReferenceVideos().stream()
                .allMatch(input -> input != null && input.getDurationMs() != null && input.getDurationMs() > 0);
    }

    default void normalizeRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {}

    default void validateRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {}

    default void validateRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, boolean planned) {
        validateRequest(modelConfig, request);
    }

    ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request);

    ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId);
}
