package cn.tolim.righthand.application.core.storyboard.support;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class StoryboardDurationResolver {
    public static final String SOURCE_STORYBOARD_SUGGESTION = "STORYBOARD_SUGGESTION";
    public static final String SOURCE_REQUEST = "REQUEST";
    public static final String SOURCE_MODEL_DEFAULT = "MODEL_DEFAULT";
    public static final String SOURCE_LEGACY_FALLBACK = "LEGACY_FALLBACK";

    private static final String SCRIPT_PARAM_DURATION_KEY = "视频时长建议秒";
    private static final String CAPABILITY_DURATION_OPTIONS = "durationOptions";
    private static final String CAPABILITY_DEFAULT_DURATION = "defaultDurationSeconds";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private StoryboardDurationResolver() {}

    public static Integer parseRecommendedDuration(String scriptParams) {
        if (StrUtil.isBlank(scriptParams)) {
            return null;
        }
        try {
            JsonNode value = OBJECT_MAPPER.readTree(scriptParams).get(SCRIPT_PARAM_DURATION_KEY);
            if (Objects.isNull(value) || value.isNull()) {
                return null;
            }
            if (value.isIntegralNumber() && value.canConvertToInt()) {
                return positiveOrNull(value.intValue());
            }
            if (value.isTextual() && StrUtil.isNotBlank(value.textValue())) {
                return positiveOrNull(Integer.valueOf(value.textValue().trim()));
            }
        } catch (Exception ignore) {
            return null;
        }
        return null;
    }

    public static String explainRecommendedDurationMiss(String scriptParams) {
        if (StrUtil.isBlank(scriptParams)) {
            return "script_params为空";
        }
        try {
            JsonNode value = OBJECT_MAPPER.readTree(scriptParams).get(SCRIPT_PARAM_DURATION_KEY);
            if (Objects.isNull(value) || value.isNull()) {
                return "缺少视频时长建议秒";
            }
            if (value.isIntegralNumber() && value.canConvertToInt()) {
                return value.intValue() <= 0 ? "视频时长建议秒<=0" : "未知";
            }
            if (value.isTextual()) {
                String text = value.textValue();
                if (StrUtil.isBlank(text)) {
                    return "视频时长建议秒不是有效整数";
                }
                try {
                    int parsed = Integer.parseInt(text.trim());
                    return parsed <= 0 ? "视频时长建议秒<=0" : "未知";
                } catch (NumberFormatException ex) {
                    return "视频时长建议秒不是有效整数";
                }
            }
            return "视频时长建议秒不是有效整数";
        } catch (Exception ex) {
            return "script_params格式错误";
        }
    }

    public static Resolution resolve(
            Integer requestDuration,
            Integer recommendedDuration,
            boolean useRecommendation,
            boolean single,
            AiModelConfigVo modelConfig) {
        Integer requested = requestDuration == null ? null : normalizeExplicitRequest(requestDuration, modelConfig);
        Integer recommended = positiveOrNull(recommendedDuration);
        Integer candidate;
        String source;

        if (useRecommendation && single && Objects.nonNull(requested)) {
            candidate = requested;
            source = SOURCE_REQUEST;
        } else if (useRecommendation && Objects.nonNull(recommended)) {
            candidate = recommended;
            source = SOURCE_STORYBOARD_SUGGESTION;
        } else if (Objects.nonNull(requested)) {
            candidate = requested;
            source = SOURCE_REQUEST;
        } else {
            candidate = resolveModelDefaultCandidate(modelConfig);
            source = SOURCE_MODEL_DEFAULT;
        }
        Integer normalized = SOURCE_REQUEST.equals(source)
                ? normalizeExplicitRequest(candidate, modelConfig)
                : normalize(candidate, modelConfig);
        return new Resolution(normalized, Objects.nonNull(candidate) ? source : null);
    }

    private static Integer normalizeExplicitRequest(Integer candidate, AiModelConfigVo modelConfig) {
        if (Objects.isNull(candidate)) {
            return null;
        }
        if (candidate == -1 && declaresAdaptiveDuration(modelConfig)) {
            return candidate;
        }
        if (candidate <= 0) {
            log.info(Messages.get("log.application_core.storyboard.support.storyboard_duration_resolver.1", candidate));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_duration_resolver.1"));
        }
        Integer positiveCandidate = candidate;
        List<Integer> allowed = readDurationOptions(modelConfig);
        if (CollectionUtil.isNotEmpty(allowed) && !allowed.contains(positiveCandidate)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.support.storyboard_duration_resolver.2",
                    positiveCandidate,
                    allowed));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_duration_resolver.2"));
        }
        return positiveCandidate;
    }

    public static Integer resolveModelDefaultDuration(AiModelConfigVo modelConfig) {
        return normalize(resolveModelDefaultCandidate(modelConfig), modelConfig);
    }

    public static Integer normalize(Integer candidate, AiModelConfigVo modelConfig) {
        Integer positiveCandidate = positiveOrNull(candidate);
        if (Objects.isNull(positiveCandidate)) {
            return null;
        }
        List<Integer> allowed = readDurationOptions(modelConfig);
        if (CollectionUtil.isEmpty(allowed)) {
            return positiveCandidate;
        }
        for (Integer option : allowed) {
            if (option >= positiveCandidate) {
                return option;
            }
        }
        return allowed.get(allowed.size() - 1);
    }

    private static Integer resolveModelDefaultCandidate(AiModelConfigVo modelConfig) {
        if (Objects.isNull(modelConfig)) {
            return null;
        }
        Integer capabilityDefault = readPositiveInt(modelConfig.getCapabilityJson(), CAPABILITY_DEFAULT_DURATION);
        if (Objects.nonNull(capabilityDefault)) {
            return capabilityDefault;
        }
        Integer modelDefault = positiveOrNull(modelConfig.getDefaultDurationSeconds());
        if (Objects.nonNull(modelDefault)) {
            return modelDefault;
        }
        List<Integer> configuredOrder = readDurationOptionsInConfiguredOrder(modelConfig);
        return CollectionUtil.isEmpty(configuredOrder) ? null : configuredOrder.get(0);
    }

    private static List<Integer> readDurationOptions(AiModelConfigVo modelConfig) {
        List<Integer> options = readDurationOptionsInConfiguredOrder(modelConfig);
        if (CollectionUtil.isEmpty(options)) {
            return Collections.emptyList();
        }
        List<Integer> sorted = new ArrayList<>(options);
        Collections.sort(sorted);
        return sorted;
    }

    private static List<Integer> readDurationOptionsInConfiguredOrder(AiModelConfigVo modelConfig) {
        if (Objects.isNull(modelConfig) || StrUtil.isBlank(modelConfig.getCapabilityJson())) {
            return Collections.emptyList();
        }
        try {
            JsonNode node =
                    OBJECT_MAPPER.readTree(modelConfig.getCapabilityJson()).get(CAPABILITY_DURATION_OPTIONS);
            if (Objects.isNull(node) || !node.isArray()) {
                return Collections.emptyList();
            }
            Set<Integer> options = new LinkedHashSet<>();
            for (JsonNode item : node) {
                if (item.isIntegralNumber() && item.canConvertToInt() && item.intValue() > 0) {
                    options.add(item.intValue());
                }
            }
            return new ArrayList<>(options);
        } catch (Exception ignore) {
            return Collections.emptyList();
        }
    }

    private static Integer readPositiveInt(String json, String field) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JsonNode value = OBJECT_MAPPER.readTree(json).get(field);
            if (Objects.nonNull(value) && value.isIntegralNumber() && value.canConvertToInt()) {
                return positiveOrNull(value.intValue());
            }
        } catch (Exception ignore) {
            return null;
        }
        return null;
    }

    private static Integer positiveOrNull(Integer value) {
        return Objects.nonNull(value) && value > 0 ? value : null;
    }

    private static boolean declaresAdaptiveDuration(AiModelConfigVo config) {
        if (config == null || StrUtil.isBlank(config.getCapabilityJson())) return false;
        try {
            JsonNode values = OBJECT_MAPPER.readTree(config.getCapabilityJson()).path(CAPABILITY_DURATION_OPTIONS);
            if (!values.isArray()) return false;
            for (JsonNode value : values) {
                if (value.isIntegralNumber() && value.intValue() == -1) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public record Resolution(Integer durationSeconds, String source) {}
}
