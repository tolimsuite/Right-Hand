package cn.tolim.righthand.application.core.tokendance.provider.common;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.MediaInternalOptionKeys;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.OpenAiCompatiblePayloadResolver;
import cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class TokenDancePayloadSupport {
    private TokenDancePayloadSupport() {}

    public static void requireModel(AiModelConfigVo modelConfig, Set<String> protocols) {
        if (modelConfig == null
                || (!TokenDanceProtocols.isTokenDance(modelConfig.getProviderCode())
                        && !OpenAiResponsesProtocol.isOfficialRoute(modelConfig))
                || protocols == null
                || protocols.stream()
                        .noneMatch(value -> TokenDanceProtocols.matches(value, modelConfig.getProtocol()))) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.4"));
        }
        if (StrUtil.isBlank(modelConfig.getBaseUrl()) || StrUtil.isBlank(modelConfig.getApiKey())) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.common.default_token_dance_transport.13"));
        }
    }

    public static String upstreamModel(AiModelConfigVo config, String requested) {
        if (StrUtil.isNotBlank(requested)
                && config != null
                && !requested.trim().equalsIgnoreCase(StrUtil.blankToDefault(config.getModelCode(), ""))
                && !requested.trim().equalsIgnoreCase(StrUtil.blankToDefault(config.getRealModelCode(), ""))) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.common.token_dance_payload_support.1"));
        }
        String model = ModelCodeResolver.resolveUpstreamModel(config, requested);
        if (StrUtil.isBlank(model)) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.4"));
        }
        return model;
    }

    public static Map<String, Object> mergedOptions(AiModelConfigVo config, Map<String, Object> requestOptions) {
        Map<String, Object> raw = OpenAiCompatiblePayloadResolver.mergeExtraBody(
                config == null ? null : config.getExtraBodyJson(),
                config == null ? null : config.getModelExtraBodyJson(),
                requestOptions);
        return raw == null ? new LinkedHashMap<>() : new LinkedHashMap<>(raw);
    }

    public static Map<String, Object> requestScopedOptions(
            AiModelConfigVo config, Map<String, Object> requestOptions, Set<String> safeConfigKeys) {
        Map<String, Object> configured = mergedOptions(config, null);
        Map<String, Object> result = new LinkedHashMap<>();
        if (safeConfigKeys != null) {
            for (String key : safeConfigKeys) {
                Object value = configured.get(key);
                if (value != null) {
                    result.put(key, value);
                }
            }
        }
        if (requestOptions != null && !requestOptions.isEmpty()) {
            result.putAll(requestOptions);
        }
        return result;
    }

    public static void copyAllowlisted(Map<String, Object> target, Map<String, Object> source, Set<String> allowed) {
        if (source == null || allowed == null) {
            return;
        }
        for (String key : allowed) {
            Object value = source.get(key);
            if (value != null) {
                target.put(key, value);
            }
        }
    }

    public static void rejectUnknownRequestOptions(
            AiModelConfigVo config, Map<String, Object> options, Set<String> allowed) {
        Set<String> configured = new LinkedHashSet<>(allowed);
        if (config != null && config.getCapabilityCode() != null && config.getRequestMappings() != null) {
            for (var mapping : config.getRequestMappings()) {
                String source = mapping.getSource();
                if (source != null && source.startsWith("options.")) {
                    String field = source.substring("options.".length()).split("\\.")[0];
                    configured.add(field);
                }
            }
        }
        rejectUnknownRequestOptions(options, configured);
    }

    public static void rejectUnknownRequestOptions(Map<String, Object> options, Set<String> allowed) {
        if (options == null || options.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : options.entrySet()) {
            String key = entry.getKey();
            if (entry.getValue() != null
                    && (key == null
                            || !allowed.contains(key)
                                    && !MediaInternalOptionKeys.isInternal(key)
                                    && !"payloadSnapshot".equals(key))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.tokendance.provider.common.token_dance_payload_support.2"));
            }
        }
    }

    public static void rejectUnpricedHostedTools(Object raw) {
        if (raw == null) {
            return;
        }
        if (!(raw instanceof Iterable<?> tools)) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.common.token_dance_payload_support.3"));
        }
        for (Object value : tools) {
            if (!(value instanceof Map<?, ?> tool)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.tokendance.provider.common.token_dance_payload_support.3"));
            }
            Object type = tool.get("type");
            if (type == null) {
                continue;
            }
            if (!(type instanceof CharSequence sequence)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.tokendance.provider.common.token_dance_payload_support.3"));
            }
            String normalized = sequence.toString().trim().toLowerCase(java.util.Locale.ROOT);
            if (!Set.of("function", "custom").contains(normalized)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.tokendance.provider.common.token_dance_payload_support.4"));
            }
        }
    }

    public static String text(Map<String, Object> options, String... keys) {
        if (options == null) {
            return null;
        }
        for (String key : keys) {
            Object value = options.get(key);
            String text = value == null ? null : StrUtil.trimToNull(String.valueOf(value));
            if (text != null) {
                return text;
            }
        }
        return null;
    }

    public static Boolean bool(Map<String, Object> options, String... keys) {
        String value = text(options, keys);
        if (value == null) {
            return null;
        }
        if ("true".equalsIgnoreCase(value) || "1".equals(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value) || "0".equals(value)) {
            return Boolean.FALSE;
        }
        throw new ServiceException(
                Messages.get("error.application_core.tokendance.provider.common.token_dance_payload_support.5"));
    }

    public static List<String> urls(Object raw) {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        appendUrls(values, raw);
        return new ArrayList<>(values);
    }

    private static void appendUrls(Set<String> target, Object raw) {
        if (raw instanceof Iterable<?> iterable) {
            for (Object value : iterable) {
                appendUrls(target, value);
            }
            return;
        }
        if (raw instanceof Map<?, ?> map) {
            for (String key : List.of("url", "sampleUrl", "imageUrl", "videoUrl", "audioUrl")) {
                if (map.get(key) != null) {
                    appendUrls(target, map.get(key));
                    return;
                }
            }
            for (String key : List.of("image_url", "video_url", "audio_url")) {
                if (map.get(key) != null) {
                    appendUrls(target, map.get(key));
                    return;
                }
            }
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.tokendance.provider.common.token_dance_payload_support.6"));
        }
        if (raw instanceof CharSequence sequence) {
            String value = StrUtil.trimToNull(sequence.toString());
            if (value != null) {
                target.add(value);
            }
            return;
        }
        if (raw != null) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.tokendance.provider.common.token_dance_payload_support.6"));
        }
    }

    public static List<String> concatUrls(String first, Object... groups) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(first)) {
            result.add(first.trim());
        }
        if (groups != null) {
            for (Object group : groups) {
                appendUrls(result, group);
            }
        }
        return new ArrayList<>(result);
    }

    public static void rejectUnknownProtocol(String protocol) {
        throw new ServiceException(
                Messages.get("error.application_core.tokendance.provider.common.token_dance_payload_support.7"));
    }

    public static boolean sameProtocol(String left, String right) {
        return Objects.nonNull(left) && Objects.nonNull(right) && left.equalsIgnoreCase(right.trim());
    }
}
