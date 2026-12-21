package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DeepSeekFimTextProviderClient extends GenericOpenAiCompatibleTextProviderClient {
    private static final Set<String> FIELDS = Set.of(
            "suffix",
            "max_tokens",
            "temperature",
            "top_p",
            "stop",
            "echo",
            "frequency_penalty",
            "presence_penalty",
            "logprobs");
    private static final Set<String> REQUEST_FIELDS = Set.of(
            "suffix",
            "max_tokens",
            "max_completion_tokens",
            "maxOutputTokens",
            "temperature",
            "top_p",
            "stop",
            "echo",
            "frequency_penalty",
            "presence_penalty",
            "logprobs");

    @Override
    public String protocol() {
        return "deepseek:fim";
    }

    @Override
    public boolean supportsModel(String modelName) {
        return false;
    }

    @Override
    protected boolean supportsTextCompletions() {
        return true;
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        if (request == null)
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.1"));
        DeepSeekRequestOptions.validate(request.getOptions(), REQUEST_FIELDS);
        if (Boolean.TRUE.equals(request.getReasoningEnabled())
                || request.getMessages() != null && !request.getMessages().isEmpty())
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.2"));
        if (request.getPrompt() == null || request.getPrompt().isBlank())
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.1"));
        if (TextOutputLimitResolver.resolveProviderCap(modelConfig, request.getOptions()) > 4096)
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.3"));
        if (request.getOptions() != null)
            for (var entry : request.getOptions().entrySet()) {
                if (!DeepSeekRequestOptions.internal(entry.getKey())
                        && !FIELDS.contains(entry.getKey())
                        && !Set.of("max_completion_tokens", "maxOutputTokens").contains(entry.getKey()))
                    fail(Messages.get(
                            "error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.4"));
            }
        Object suffix =
                request.getOptions() == null ? null : request.getOptions().get("suffix");
        if (suffix != null && !(suffix instanceof String))
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.5"));
        if (request.getOptions() != null) {
            Map<String, Object> values = request.getOptions();
            DeepSeekRequestOptions.range(values, "temperature", 0, 2, false);
            DeepSeekRequestOptions.range(values, "top_p", Double.MIN_VALUE, 1, false);
            DeepSeekRequestOptions.range(values, "logprobs", 0, 20, true);
            Object echo = values.get("echo");
            if (echo != null && !(echo instanceof Boolean))
                fail(Messages.get("error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.6"));
            if (Boolean.TRUE.equals(echo) && (suffix != null || values.get("logprobs") != null))
                fail(Messages.get("error.application_core.media.provider.impl.deep_seek_fim_text_provider_client.7"));
        }
    }

    @Override
    protected Map<String, Object> normalizeProviderOptions(
            AiModelConfigVo config, MediaTextGenerateRequest request, Map<String, Object> source) {
        validateRequest(config, request);
        Map<String, Object> options = new LinkedHashMap<>();
        if (source != null)
            for (String field : FIELDS) if (source.get(field) != null) options.put(field, source.get(field));
        if (source != null && source.get("max_completion_tokens") != null)
            options.put("max_tokens", source.get("max_completion_tokens"));
        options.remove("frequency_penalty");
        options.remove("presence_penalty");
        return options;
    }

    @Override
    protected String buildBody(
            String model,
            List<Map<String, Object>> messages,
            boolean stream,
            Map<String, Object> options,
            MediaTextGenerateRequest request) {
        Map<String, Object> body = new LinkedHashMap<>(options);
        body.put("model", model);
        body.put("prompt", request.getPrompt());
        body.put("stream", stream);
        if (stream) body.put("stream_options", Map.of("include_usage", true));
        String json = cn.hutool.json.JSONUtil.toJsonStr(body);
        if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 48 * 1024 * 1024)
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_structured_output.10"));
        return json;
    }

    private static void fail(String message) {
        log.info(
                Messages.get("log.application_core.media.provider.impl.deep_seek_fim_text_provider_client.1", message));
        throw new ServiceException(message);
    }
}
