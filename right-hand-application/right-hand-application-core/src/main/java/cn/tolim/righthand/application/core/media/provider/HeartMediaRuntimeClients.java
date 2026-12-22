package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;

/**
 * Marker clients for models whose {@code invocationMode} is HEART.
 *
 * <p>They never call an upstream provider directly. They only let the normal preparation code pass
 * through protocol-specific validation, because those checks belong to the legacy direct vendors.
 * The actual request is always submitted by HeartOrchestrationService after all generic capability
 * validation has run. Returning one of these clients is decided by invocation mode, not by protocol.
 */
public final class HeartMediaRuntimeClients {
    private HeartMediaRuntimeClients() {}

    public static ImageProviderClient image(String protocol) {
        return new HeartImageClient(protocol);
    }

    public static VideoProviderClient video(String protocol) {
        return new HeartVideoClient(protocol);
    }

    public static AudioProviderClient audio(String protocol) {
        return new HeartAudioClient(protocol);
    }

    private static String heartbeatProtocol(String protocol, String fallback) {
        return protocol == null || protocol.isBlank() ? fallback : protocol.trim();
    }

    private static IllegalStateException heartOnly() {
        return new IllegalStateException("Heart-managed media must be submitted through HeartOrchestrationService");
    }

    private static final class HeartImageClient implements ImageProviderClient {
        private final String protocol;

        private HeartImageClient(String protocol) {
            this.protocol = heartbeatProtocol(protocol, "tokenhub-image");
        }

        @Override
        public String protocol() {
            return protocol;
        }

        @Override
        public boolean usesSynchronousExecution(AiModelConfigVo modelConfig) {
            return true;
        }

        @Override
        public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
            throw heartOnly();
        }

        @Override
        public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
            throw heartOnly();
        }
    }

    private static final class HeartVideoClient implements VideoProviderClient {
        private final String protocol;

        private HeartVideoClient(String protocol) {
            this.protocol = heartbeatProtocol(protocol, "tokenhub-video");
        }

        @Override
        public String protocol() {
            return protocol;
        }

        @Override
        public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
            throw heartOnly();
        }

        @Override
        public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
            throw heartOnly();
        }
    }

    private static final class HeartAudioClient implements AudioProviderClient {
        private final String protocol;

        private HeartAudioClient(String protocol) {
            this.protocol = heartbeatProtocol(protocol, "tokenhub-audio");
        }

        @Override
        public String protocol() {
            return protocol;
        }

        @Override
        public boolean usesSynchronousExecution(AiModelConfigVo modelConfig, MediaAudioGenerateRequest request) {
            return true;
        }

        @Override
        public boolean usesStructuredInput() {
            return true;
        }

        @Override
        public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaAudioGenerateRequest request) {
            throw heartOnly();
        }

        @Override
        public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
            throw heartOnly();
        }
    }
}
