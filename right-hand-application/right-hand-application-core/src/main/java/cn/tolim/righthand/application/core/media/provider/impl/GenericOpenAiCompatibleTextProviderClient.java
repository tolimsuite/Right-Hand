package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.OpenAiCompatibleConstants;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.OpenAiCompatiblePayloadResolver;
import cn.tolim.righthand.application.core.media.provider.OpenAiStyleChatStream;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.TextChatOpenAiPayloadBuilder;
import cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver;
import cn.tolim.righthand.application.core.media.provider.TextProviderClient;
import cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver;
import cn.tolim.righthand.application.core.media.provider.TextStreamCallbacks;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class GenericOpenAiCompatibleTextProviderClient implements TextProviderClient {

    @Override
    public String protocol() {
        return OpenAiCompatibleConstants.PROTOCOL_TEXT;
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        if (request == null)
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.1"));
        if (modelConfig == null)
            throw new IllegalArgumentException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        TextOutputLimitResolver.normalize(request, modelConfig);
        prepareBody(
                modelConfig,
                request,
                cn.tolim.righthand.application.core.media.provider.TextGenerationControl.isStreaming(request));
    }

    protected final String prepareBody(AiModelConfigVo modelConfig, MediaTextGenerateRequest request, boolean stream) {
        if (supportsToolMessages()) {
            cn.tolim.righthand.application.core.tokendance.provider.text.TokenDanceToolMessages.validate(
                    modelConfig, request);
        }
        String model = resolveEffectiveModel(modelConfig, request);
        List<Map<String, Object>> messages =
                TextChatOpenAiPayloadBuilder.buildMessageMaps(modelConfig, request, supportsToolMessages());
        Map<String, Object> options = OpenAiCompatiblePayloadResolver.mergeExtraBody(
                modelConfig.getExtraBodyJson(), modelConfig.getModelExtraBodyJson(), request.getOptions());
        options = TextReasoningOptionsResolver.resolveOpenAiCompatible(modelConfig, request, options);
        options = normalizeProviderOptions(modelConfig, request, options);
        options = cn.tolim.righthand.application.core.media.provider.StructuredOutputSupport.applyJsonModeIfSupported(
                modelConfig, messages, options, stream);
        return cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody
                .applyJsonAfterRuntimeNormalization(
                        modelConfig,
                        buildBody(model, messages, stream, options, request),
                        request,
                        TextReasoningOptionsResolver.RuntimeNormalization.OPENAI_CHAT);
    }

    @Override
    public void validateProviderConfiguration(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        if (modelConfig == null) {
            throw cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSent(
                    Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        if (StringUtils.isBlank(modelConfig.getApiKey())) {
            throw cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSent(
                    OpenAiCompatibleConstants.ERROR_API_KEY_EMPTY);
        }
        try {
            String url = OpenAiCompatiblePayloadResolver.buildApiUrl(
                    modelConfig.getBaseUrl(), resolveApiSuffix(modelConfig, request), modelConfig.getExtraQueryJson());
            if (StringUtils.isBlank(url)) {
                throw new IllegalArgumentException(OpenAiCompatibleConstants.ERROR_BASE_URL_EMPTY);
            }
            URI.create(url);
            OpenAiStyleChatStream.validateRequestConfiguration(
                    url,
                    modelConfig.getApiKey(),
                    modelConfig.getAuthHeader(),
                    modelConfig.getAuthPrefix(),
                    OpenAiCompatiblePayloadResolver.parseExtraHeaders(modelConfig.getExtraHeadersJson()));
        } catch (IllegalArgumentException invalidUrl) {
            throw cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSent(
                    Messages.get("error.application_core.media.provider.impl.gemini_text_provider_client.1"));
        }
        if (StringUtils.isBlank(resolveEffectiveModel(modelConfig, request))) {
            throw cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSent(Messages.get(
                    "error.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.2"));
        }
    }

    @Override
    public void streamChat(AiModelConfigVo modelConfig, MediaTextGenerateRequest request, TextStreamCallbacks callbacks)
            throws IOException {
        TextOutputLimitResolver.normalize(request, modelConfig);
        String url = resolveUrlOrFail(modelConfig, request, callbacks, true);
        if (url == null) {
            return;
        }
        String apiKey = modelConfig != null ? modelConfig.getApiKey() : null;
        if (StringUtils.isBlank(apiKey)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.1",
                    modelConfig == null ? null : modelConfig.getProviderCode(),
                    modelConfig == null ? null : modelConfig.getModelCode()));
            callbacks.onFailure(
                    cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSentEvidence(
                            OpenAiCompatibleConstants.ERROR_API_KEY_EMPTY));
            return;
        }
        String model = resolveEffectiveModel(modelConfig, request);
        String body = prepareBody(modelConfig, request, true);
        Map<String, String> extraHeaders =
                OpenAiCompatiblePayloadResolver.parseExtraHeaders(modelConfig.getExtraHeadersJson());
        log.info(Messages.get(
                "log.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.2",
                modelConfig.getProviderCode(),
                model));
        OpenAiStyleChatStream.postSseStream(
                url,
                apiKey,
                modelConfig.getAuthHeader(),
                modelConfig.getAuthPrefix(),
                extraHeaders,
                body,
                callbacks,
                supportsToolMessages()
                        && cn.tolim.righthand.application.core.tokendance.provider.text.TokenDanceToolMessages
                                .requested(request),
                supportsTextCompletions());
    }

    @Override
    public boolean supportsNativeNonStream(MediaTextGenerateRequest request) {
        return true;
    }

    @Override
    public ProviderSubmitResult chatSync(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        TextOutputLimitResolver.normalize(request, modelConfig);
        String url = OpenAiCompatiblePayloadResolver.buildApiUrl(
                modelConfig != null ? modelConfig.getBaseUrl() : null,
                resolveApiSuffix(modelConfig, request),
                modelConfig != null ? modelConfig.getExtraQueryJson() : null);
        if (url == null) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.3",
                    modelConfig == null ? null : modelConfig.getProviderCode(),
                    modelConfig == null ? null : modelConfig.getModelCode()));
            return cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSentEvidence(
                            OpenAiCompatibleConstants.ERROR_BASE_URL_EMPTY)
                    .toSubmitResult();
        }
        String apiKey = modelConfig.getApiKey();
        if (StringUtils.isBlank(apiKey)) {
            return cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSentEvidence(
                            OpenAiCompatibleConstants.ERROR_API_KEY_EMPTY)
                    .toSubmitResult();
        }
        String model = resolveEffectiveModel(modelConfig, request);
        String body = prepareBody(modelConfig, request, false);
        Map<String, String> extraHeaders =
                OpenAiCompatiblePayloadResolver.parseExtraHeaders(modelConfig.getExtraHeadersJson());
        log.info(Messages.get(
                "log.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.4",
                modelConfig.getProviderCode(),
                model));
        return OpenAiStyleChatStream.postJsonSync(
                url,
                apiKey,
                modelConfig.getAuthHeader(),
                modelConfig.getAuthPrefix(),
                extraHeaders,
                body,
                supportsToolMessages()
                        && cn.tolim.righthand.application.core.tokendance.provider.text.TokenDanceToolMessages
                                .requested(request),
                supportsTextCompletions());
    }

    protected boolean supportsToolMessages() {
        return OpenAiCompatibleConstants.PROTOCOL_TEXT.equalsIgnoreCase(protocol());
    }

    @Override
    public boolean supportsNativeToolCalling() {
        return supportsToolMessages();
    }

    protected boolean supportsTextCompletions() {
        return false;
    }

    protected String buildBody(
            String model,
            List<Map<String, Object>> messages,
            boolean stream,
            Map<String, Object> options,
            MediaTextGenerateRequest request) {
        return TextChatOpenAiPayloadBuilder.buildChatCompletionsJsonBody(model, messages, stream, options);
    }

    protected Map<String, Object> normalizeProviderOptions(
            AiModelConfigVo modelConfig, MediaTextGenerateRequest request, Map<String, Object> options) {
        return options;
    }

    protected String resolveApiSuffix(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        return modelConfig == null ? null : modelConfig.getApiSuffix();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .errorMessage(Messages.get("error.application_core.media.provider.impl.agnes_image_provider_client.3"))
                .querySuccessful(Boolean.FALSE)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    protected String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        String resolved =
                ModelCodeResolver.resolveUpstreamModel(modelConfig, request == null ? null : request.getModelName());
        if (StrUtil.isNotBlank(resolved)) {
            return resolved;
        }
        return OpenAiCompatibleConstants.DEFAULT_TEXT_MODEL;
    }

    private String resolveUrlOrFail(
            AiModelConfigVo modelConfig,
            MediaTextGenerateRequest request,
            TextStreamCallbacks callbacks,
            boolean isStream) {
        String baseUrl = modelConfig != null ? modelConfig.getBaseUrl() : null;
        String apiSuffix = resolveApiSuffix(modelConfig, request);
        if (StringUtils.isBlank(baseUrl)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.5",
                    isStream
                            ? Messages.get(
                                    "error.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.3")
                            : Messages.get(
                                    "error.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.4"),
                    modelConfig == null ? null : modelConfig.getProviderCode()));
            callbacks.onFailure(
                    cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSentEvidence(
                            OpenAiCompatibleConstants.ERROR_BASE_URL_EMPTY));
            return null;
        }
        if (StringUtils.isBlank(apiSuffix)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.6",
                    isStream
                            ? Messages.get(
                                    "error.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.3")
                            : Messages.get(
                                    "error.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.4"),
                    modelConfig == null ? null : modelConfig.getModelCode()));
            callbacks.onFailure(
                    cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy.notSentEvidence(
                            OpenAiCompatibleConstants.ERROR_API_SUFFIX_EMPTY));
            return null;
        }
        return OpenAiCompatiblePayloadResolver.buildApiUrl(baseUrl, apiSuffix, modelConfig.getExtraQueryJson());
    }
}
