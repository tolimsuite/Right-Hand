package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.StructuredOutputSupport;
import cn.tolim.righthand.application.core.media.provider.TextGenerationControl;
import cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver;
import cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver;
import cn.tolim.righthand.application.core.tokendance.provider.text.TokenDanceToolMessages;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DeepSeekTextProviderClient extends GenericOpenAiCompatibleTextProviderClient {
    public static final String PROTOCOL = "deepseek:chat-completions";
    private static final Set<String> DETAILS = Set.of("auto", "low", "high", "original");
    private static final Set<String> FIELDS = Set.of(
            "max_tokens",
            "max_completion_tokens",
            "maxOutputTokens",
            "temperature",
            "top_p",
            "stop",
            "tools",
            "tool_choice",
            "response_format",
            "logprobs",
            "top_logprobs",
            "user_id",
            "frequency_penalty",
            "presence_penalty");

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public boolean supportsModel(String modelName) {
        return false;
    }

    @Override
    protected boolean supportsToolMessages() {
        return true;
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        validateInputs(modelConfig, request);
        Map<String, Object> normalized =
                request.getOptions() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getOptions());
        DeepSeekToolOutputConstraint.apply(modelConfig, normalized);
        request.setOptions(normalized);
        TextOutputLimitResolver.normalize(request, modelConfig);
        String prepared = prepareBody(
                modelConfig,
                request,
                DeepSeekStructuredOutput.requested(request) || TextGenerationControl.isStreaming(request));
        resolveApiSuffix(modelConfig, request);
        if (DeepSeekStructuredOutput.requested(request)) {
            DeepSeekStructuredOutput.body(prepared, request);
        }
    }

    private void validateInputs(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        if (request == null)
            throw reject(Messages.get("error.application_core.media.provider.impl.deep_seek_text_provider_client.1"));
        TokenDanceToolMessages.validate(modelConfig, request);
        Map<String, Object> options = request.getOptions();
        DeepSeekRequestOptions.validate(options, FIELDS);
        if (options != null) {
            Object format = options.get("response_format");
            if (format != null
                    && (!(format instanceof Map<?, ?> value)
                            || value.size() != 1
                            || value.get("type") == null
                            || !Set.of("text", "json_object").contains(value.get("type"))))
                throw reject(
                        Messages.get("error.application_core.media.provider.impl.deep_seek_text_provider_client.2"));
            Object choice = options.get("tool_choice");
            if (choice != null
                    && !(choice instanceof Map<?, ?>)
                    && !Set.of("auto", "none", "required").contains(choice))
                throw reject(
                        Messages.get("error.application_core.tokendance.provider.text.token_dance_tool_messages.15"));
            if (choice instanceof Map<?, ?> value
                    && (!"function".equals(value.get("type"))
                            || !(value.get("function") instanceof Map<?, ?> function)
                            || !(function.get("name") instanceof String)))
                throw reject(
                        Messages.get("error.application_core.tokendance.provider.text.token_dance_tool_messages.15"));
            if (!Boolean.FALSE.equals(request.getReasoningEnabled())
                    && ("required".equals(choice) || choice instanceof Map<?, ?>))
                throw reject(
                        Messages.get("error.application_core.media.provider.impl.deep_seek_text_provider_client.3"));
            if (choice instanceof Map<?, ?> value) {
                Object name = ((Map<?, ?>) value.get("function")).get("name");
                if (!(options.get("tools") instanceof java.util.Collection<?> definitions)
                        || definitions.stream()
                                .noneMatch(item -> item instanceof Map<?, ?> tool
                                        && tool.get("function") instanceof Map<?, ?> function
                                        && name.equals(function.get("name"))))
                    throw reject(Messages.get(
                            "error.application_core.media.provider.impl.deep_seek_text_provider_client.4"));
            }
        }
        boolean tools =
                options != null && options.get("tools") instanceof java.util.Collection<?> values && !values.isEmpty();
        if (request.getMessages() == null) return;
        for (var message : request.getMessages()) {
            if (message == null) continue;
            String role = message.getRole() == null
                    ? "user"
                    : message.getRole().trim().toLowerCase(java.util.Locale.ROOT);
            if (!Set.of("system", "user", "assistant", "tool").contains(role))
                throw reject(
                        Messages.get(
                                "error.application_core.tokendance.provider.text.token_dance_anthropic_messages_text_provider_client.2"));
            message.setRole(role);
            if (tools
                    && !Boolean.FALSE.equals(request.getReasoningEnabled())
                    && "assistant".equals(message.getRole())
                    && message.getReasoningContent() == null) {
                throw reject(
                        Messages.get("error.application_core.media.provider.impl.deep_seek_text_provider_client.5"));
            }
            if (message.getParts() == null) continue;
            for (var part : message.getParts()) {
                if (part == null || !"image".equalsIgnoreCase(part.getType())) continue;
                if (part.getDetail() != null && !DETAILS.contains(part.getDetail()))
                    throw reject(Messages.get(
                            "error.application_core.media.provider.impl.deep_seek_text_provider_client.6"));
                if (part.getUrl() != null && part.getUrl().length() > 8192)
                    throw reject(
                            Messages.get("error.application_core.media.provider.text_model_capability_validator.18"));
            }
        }
    }

    @Override
    protected Map<String, Object> normalizeProviderOptions(
            AiModelConfigVo modelConfig, MediaTextGenerateRequest request, Map<String, Object> source) {
        validateInputs(modelConfig, request);
        Map<String, Object> options = source == null ? new LinkedHashMap<>() : new LinkedHashMap<>(source);
        options.keySet()
                .removeIf(key ->
                        DeepSeekRequestOptions.internal(key) && !StructuredOutputSupport.ENABLED_KEY.equals(key));
        if (options.containsKey("max_completion_tokens"))
            options.put("max_tokens", options.remove("max_completion_tokens"));
        options.remove("frequency_penalty");
        options.remove("presence_penalty");
        DeepSeekToolOutputConstraint.apply(modelConfig, options);
        if (TextReasoningOptionsResolver.isDeepSeekFlash(modelConfig)) {
            boolean thinking =
                    options.get("thinking") instanceof Map<?, ?> value && "enabled".equals(value.get("type"));
            if (thinking) {
                options.remove("temperature");
                options.remove("presence_penalty");
                options.remove("frequency_penalty");
                if (options.get("top_p") instanceof Number value && value.doubleValue() < 0.95D)
                    options.put("top_p", 0.95D);
            } else {
                options.remove("top_p");
            }
        }
        return options;
    }

    @Override
    protected String resolveApiSuffix(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        if (DeepSeekStructuredOutput.requested(request)) return DeepSeekStructuredOutput.apiSuffix(modelConfig);
        boolean prefixCompletion = request != null
                && request.getMessages() != null
                && request.getMessages().stream()
                        .anyMatch(message -> message != null && Boolean.TRUE.equals(message.getPrefix()));
        if (prefixCompletion) {
            return "/beta/chat/completions";
        }
        return DeepSeekToolOutputConstraint.apiSuffix(
                modelConfig, request, super.resolveApiSuffix(modelConfig, request));
    }

    @Override
    protected String buildBody(
            String model,
            java.util.List<Map<String, Object>> messages,
            boolean stream,
            Map<String, Object> options,
            MediaTextGenerateRequest request) {
        for (Map<String, Object> message : messages)
            if (message.get("content") instanceof java.util.List<?> parts)
                for (Object part : parts)
                    if (part instanceof Map<?, ?> item && item.get("image_url") instanceof Map<?, ?> source) {
                        source.remove("mime_type");
                        source.remove("fps");
                    }
        String body = super.buildBody(model, messages, stream, options, request);
        if (body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 48 * 1024 * 1024)
            throw reject(Messages.get("error.application_core.media.provider.impl.deep_seek_structured_output.10"));
        return body;
    }

    private static ServiceException reject(String message) {
        log.info(Messages.get("log.application_core.media.provider.impl.deep_seek_text_provider_client.1", message));
        return new ServiceException(message);
    }

    @Override
    public void streamChat(
            AiModelConfigVo modelConfig,
            MediaTextGenerateRequest request,
            cn.tolim.righthand.application.core.media.provider.TextStreamCallbacks callbacks)
            throws java.io.IOException {
        if (!DeepSeekStructuredOutput.requested(request)) {
            super.streamChat(modelConfig, request, callbacks);
            return;
        }
        validateRequest(modelConfig, request);
        validateProviderConfiguration(modelConfig, request);
        String body = DeepSeekStructuredOutput.body(prepareBody(modelConfig, request, true), request);
        String url = cn.tolim.righthand.application.core.media.provider.OpenAiCompatiblePayloadResolver.buildApiUrl(
                modelConfig.getBaseUrl(), resolveApiSuffix(modelConfig, request), modelConfig.getExtraQueryJson());
        log.info(Messages.get(
                "log.application_core.media.provider.impl.deep_seek_text_provider_client.2",
                request.getCallId(),
                modelConfig.getModelCode(),
                SecureUtil.sha256(body)));
        cn.tolim.righthand.application.core.media.provider.OpenAiResponsesStream.post(
                url,
                modelConfig.getApiKey(),
                modelConfig.getAuthHeader(),
                modelConfig.getAuthPrefix(),
                cn.tolim.righthand.application.core.media.provider.OpenAiCompatiblePayloadResolver.parseExtraHeaders(
                        modelConfig.getExtraHeadersJson()),
                body,
                callbacks);
    }

    @Override
    public boolean supportsNativeNonStream(MediaTextGenerateRequest request) {
        return !DeepSeekStructuredOutput.requested(request);
    }

    @Override
    public cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult chatSync(
            AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        return DeepSeekStructuredOutput.requested(request)
                ? submit(modelConfig, request)
                : super.chatSync(modelConfig, request);
    }
}
