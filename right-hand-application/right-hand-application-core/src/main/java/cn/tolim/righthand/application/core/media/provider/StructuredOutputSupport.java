package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class StructuredOutputSupport {

    private StructuredOutputSupport() {}

    public static final String CAPABILITY_SUPPORTS_JSON_OBJECT = "supportsJsonObject";
    public static final String CAPABILITY_SUPPORTS_JSON_SCHEMA = "supportsJsonSchema";
    public static final String ENABLED_KEY = "_right_hand_structured_output_enabled";
    public static final String NATIVE_SCHEMA_KEY = "_right_hand_structured_output_schema";

    private static final String KEY_RESPONSE_FORMAT = "response_format";

    private static final String TYPE_JSON_OBJECT = "json_object";

    private static final String KEY_MAX_TOKENS = "max_tokens";
    private static final String KEY_MAX_COMPLETION_TOKENS = "max_completion_tokens";

    private static final String KEYWORD_JSON = "json";

    public static Map<String, Object> applyJsonModeIfSupported(
            AiModelConfigVo modelConfig, List<Map<String, Object>> messages, Map<String, Object> mergedOptions) {
        return applyJsonModeIfSupported(modelConfig, messages, mergedOptions, false);
    }

    public static Map<String, Object> applyJsonModeIfSupported(
            AiModelConfigVo modelConfig,
            List<Map<String, Object>> messages,
            Map<String, Object> mergedOptions,
            boolean streaming) {
        Object nativeSchema = mergedOptions == null ? null : mergedOptions.remove(NATIVE_SCHEMA_KEY);
        boolean configured = mergedOptions != null && mergedOptions.containsKey(ENABLED_KEY);
        boolean enabled = configured && Boolean.parseBoolean(String.valueOf(mergedOptions.remove(ENABLED_KEY)));
        if (configured && !enabled && mergedOptions != null) {
            mergedOptions.remove(KEY_RESPONSE_FORMAT);
        }
        if (mergedOptions != null
                && mergedOptions.get(KEY_RESPONSE_FORMAT) instanceof Map<?, ?> format
                && "json_schema".equals(format.get("type"))
                && !supportsCapability(modelConfig, CAPABILITY_SUPPORTS_JSON_SCHEMA)) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.structured_output_support.1"));
        }
        if (enabled
                && nativeSchema instanceof Map<?, ?> schema
                && supportsCapability(modelConfig, CAPABILITY_SUPPORTS_JSON_SCHEMA)
                && !mergedOptions.containsKey(KEY_RESPONSE_FORMAT)) {
            Map<String, Object> declaration = new LinkedHashMap<>();
            declaration.put("name", "right_hand_structured_output");
            declaration.put("strict", true);
            declaration.put("schema", schema);
            mergedOptions.put(KEY_RESPONSE_FORMAT, Map.of("type", "json_schema", "json_schema", declaration));
        }
        if (streaming
                && mergedOptions != null
                && mergedOptions.get(KEY_RESPONSE_FORMAT) instanceof Map<?, ?> format
                && "json_schema".equals(format.get("type"))
                && !supportsCapability(modelConfig, "supportsJsonSchemaStreaming"))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.structured_output_support.2"));
        if (mergedOptions != null && mergedOptions.containsKey(KEY_RESPONSE_FORMAT)) {
            if (mergedOptions.get(KEY_RESPONSE_FORMAT) instanceof Map<?, ?> format
                    && TYPE_JSON_OBJECT.equals(format.get("type"))) requireJsonInstruction(messages);
            return mergedOptions;
        }
        if (!enabled) {
            return mergedOptions == null || mergedOptions.isEmpty() ? null : mergedOptions;
        }
        if (!supportsJsonObject(modelConfig)) {
            return mergedOptions;
        }
        requireJsonInstruction(messages);
        Map<String, Object> out = mergedOptions == null ? new LinkedHashMap<>() : mergedOptions;
        Map<String, Object> responseFormat = new LinkedHashMap<>();
        responseFormat.put("type", TYPE_JSON_OBJECT);
        out.put(KEY_RESPONSE_FORMAT, responseFormat);
        log.info(Messages.get(
                "log.application_core.media.provider.structured_output_support.1",
                modelConfig.getModelCode(),
                out.get(KEY_MAX_TOKENS),
                out.get(KEY_MAX_COMPLETION_TOKENS)));
        return out;
    }

    private static boolean supportsJsonObject(AiModelConfigVo modelConfig) {
        if (modelConfig == null || StrUtil.isBlank(modelConfig.getCapabilityJson())) {
            return false;
        }
        try {
            JSONObject capability = JSONUtil.parseObj(modelConfig.getCapabilityJson());
            return Boolean.TRUE.equals(capability.getBool(CAPABILITY_SUPPORTS_JSON_OBJECT, false));
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.structured_output_support.2",
                    modelConfig.getModelCode(),
                    e.getMessage()));
            return false;
        }
    }

    private static void requireJsonInstruction(List<Map<String, Object>> messages) {
        if (messagesContainJsonKeyword(messages)) return;
        log.info(Messages.get("log.application_core.media.provider.structured_output_support.3"));
        throw new IllegalArgumentException(
                Messages.get("error.application_core.media.provider.structured_output_support.3"));
    }

    private static boolean supportsCapability(AiModelConfigVo config, String key) {
        if (config == null || StrUtil.isBlank(config.getCapabilityJson())) return false;
        try {
            return Boolean.TRUE.equals(
                    JSONUtil.parseObj(config.getCapabilityJson()).getBool(key, false));
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static boolean messagesContainJsonKeyword(List<Map<String, Object>> messages) {
        if (messages == null || messages.isEmpty()) {
            return false;
        }
        for (Map<String, Object> message : messages) {
            if (message == null) {
                continue;
            }
            Object role = message.get("role");
            String roleStr = role == null ? "" : String.valueOf(role);
            if (!"system".equals(roleStr) && !"user".equals(roleStr)) {
                continue;
            }
            Object content = message.get("content");
            if (content instanceof String text && text.toLowerCase(Locale.ROOT).contains(KEYWORD_JSON)) {
                return true;
            }
            if (content instanceof List<?> parts)
                for (Object part : parts) {
                    if (part instanceof Map<?, ?> value
                            && "text".equals(value.get("type"))
                            && value.get("text") instanceof String text
                            && text.toLowerCase(Locale.ROOT).contains(KEYWORD_JSON)) return true;
                }
        }
        return false;
    }

    private static final String KEY_RESPONSE_MIME_TYPE = "responseMimeType";

    private static final String MIME_APPLICATION_JSON = "application/json";

    public static void applyGeminiJsonModeIfSupported(
            AiModelConfigVo modelConfig, boolean hasJsonKeyword, Map<String, Object> generationConfig) {
        if (generationConfig == null || !hasJsonKeyword) {
            return;
        }
        if (generationConfig.containsKey(KEY_RESPONSE_MIME_TYPE)
                || generationConfig.containsKey("responseSchema")
                || generationConfig.containsKey("responseJsonSchema")) {
            return;
        }
        if (!supportsJsonObject(modelConfig)) {
            return;
        }
        generationConfig.put(KEY_RESPONSE_MIME_TYPE, MIME_APPLICATION_JSON);
        log.info(Messages.get(
                "log.application_core.media.provider.structured_output_support.4", modelConfig.getModelCode()));
    }

    public static boolean textContainsJsonKeyword(String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(KEYWORD_JSON);
    }
}
