package cn.tolim.righthand.application.core.storyboard.support;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.model.definition.ModelParameterValidator;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoFromImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class StoryboardVideoAdvancedOptions {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TASK = "omni_reference_task_type";
    private static final String FORMAT = "output_format";
    private static final String MODEL_PARAMETERS = "modelParameters";
    /** Fields already mapped to dedicated storyboard request properties. */
    private static final Set<String> CORE_MANAGED_KEYS = Set.of(
            "prompt",
            "videoPrompt",
            "messages",
            "contents",
            "aspect_ratio",
            "ratio",
            "aspectRatio",
            "resolution",
            "quality",
            "size",
            "area",
            "duration",
            "durationSeconds",
            "count",
            "n",
            "expectedImageCount",
            "audio",
            "generate_audio",
            "generate_audio_switch",
            "generateAudio");

    private StoryboardVideoAdvancedOptions() {}

    public static void normalize(StoryboardVideoGenerateRequest request, boolean single) {
        String task = trim(request.getOmniReferenceTaskType());
        String format = trim(request.getOutputFormat());
        if (!single && (task != null || format != null || Integer.valueOf(-1).equals(request.getDurationSeconds())))
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.1"));
        if (task != null && !Set.of("reference", "edit", "extend", "auto").contains(task))
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.2"));
        request.setOmniReferenceTaskType(task);
        request.setOutputFormat(format);
        if ("edit".equals(task) || "extend".equals(task)) {
            if (request.getReferenceVideoRecordIds() == null
                    || request.getReferenceVideoRecordIds().isEmpty())
                throw new ServiceException(
                        Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.3"));
            if (trim(request.getAspectRatio()) == null) request.setAspectRatio("adaptive");
            if ("edit".equals(task) && request.getDurationSeconds() == null) request.setDurationSeconds(-1);
        }
    }

    public static Map<String, Object> merge(
            Map<String, Object> planned, StoryboardVideoGenerateRequest request, AiModelConfigVo config) {
        Map<String, Object> result = mergeModelParameters(planned, request.getModelParameters(), config);
        String task = trim(request.getOmniReferenceTaskType());
        String format = trim(request.getOutputFormat());
        if (task == null && format == null) return result;
        if (config == null || !"tokendance:seedance:generations".equals(config.getProtocol()))
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.4"));
        JsonNode capability;
        try {
            capability = JSON.readTree(config.getCapabilityJson());
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.5"));
        }
        if (capability == null)
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.5"));
        requireOption(capability, "seedanceTaskTypeOptions", task);
        requireOption(capability, "outputFormatOptions", format);
        if (task != null) result.put(TASK, task);
        if (format != null) result.put(FORMAT, format);
        return result;
    }

    /**
     * Forwards schema-declared extension fields (settings/options/extra/seed/...) of the old
     * storyboard video interface through provider options instead of silently dropping them.
     * Fields already mapped to dedicated request properties stay owned by the core flow.
     */
    public static Map<String, Object> mergeModelParameters(
            Map<String, Object> planned, Map<String, Object> submitted, AiModelConfigVo config) {
        Map<String, Object> result = new LinkedHashMap<>(planned == null ? Map.of() : planned);
        if (submitted == null || submitted.isEmpty()) return result;
        Map<String, Object> extras = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : submitted.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || CORE_MANAGED_KEYS.contains(entry.getKey()))
                continue;
            extras.put(entry.getKey(), entry.getValue());
        }
        if (extras.isEmpty()) return result;
        if (config == null || config.getResolvedDefinition() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.7"));
        ModelParameterValidator.validateKnownSubset(config.getResolvedDefinition(), extras);
        result.putAll(extras);
        return result;
    }

    public static Map<String, Object> snapshot(Map<String, Object> options) {
        return snapshot(options, null);
    }

    public static Map<String, Object> snapshot(
            Map<String, Object> options, Map<String, Object> submittedModelParameters) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (options != null)
            for (String key : new String[] {TASK, FORMAT}) {
                if (options.get(key) instanceof String value && !value.isBlank()) result.put(key, value);
            }
        if (submittedModelParameters != null && !submittedModelParameters.isEmpty()) {
            Map<String, Object> extras = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : submittedModelParameters.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || CORE_MANAGED_KEYS.contains(entry.getKey()))
                    continue;
                extras.put(entry.getKey(), entry.getValue());
            }
            if (!extras.isEmpty()) result.put(MODEL_PARAMETERS, extras);
        }
        return result;
    }

    public static Map<String, Object> read(JsonNode shot) {
        JsonNode node = shot.path("videoOptions");
        if (node.isMissingNode() || node.isNull()) return Map.of();
        if (!node.isObject())
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.6"));
        Map<String, Object> result = new LinkedHashMap<>();
        node.fields().forEachRemaining(entry -> {
            if (Set.of(TASK, FORMAT).contains(entry.getKey())) {
                if (!entry.getValue().isTextual())
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.support.storyboard_video_advanced_options.6"));
                result.put(entry.getKey(), entry.getValue().textValue());
            } else if (MODEL_PARAMETERS.equals(entry.getKey())) {
                if (!entry.getValue().isObject())
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.support.storyboard_video_advanced_options.6"));
                result.put(
                        MODEL_PARAMETERS,
                        JSON.convertValue(entry.getValue(), new TypeReference<LinkedHashMap<String, Object>>() {}));
            } else {
                throw new ServiceException(
                        Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.6"));
            }
        });
        return result;
    }

    public static void restore(StoryboardVideoGenerateRequest request, Map<String, Object> options) {
        if (options == null) return;
        request.setOmniReferenceTaskType(textOption(options, TASK));
        request.setOutputFormat(textOption(options, FORMAT));
        request.setModelParameters(modelParameters(options));
    }

    public static void restore(StoryboardVideoFromImageGenerateRequest request, Map<String, Object> options) {
        if (options == null) return;
        request.setModelParameters(modelParameters(options));
    }

    private static String textOption(Map<String, Object> options, String key) {
        Object value = options.get(key);
        if (value == null) return null;
        if (value instanceof String text) return text;
        throw new ServiceException(
                Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.6"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> modelParameters(Map<String, Object> options) {
        Object value = options.get(MODEL_PARAMETERS);
        if (value == null) return null;
        if (!(value instanceof Map<?, ?> map))
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.6"));
        Map<String, Object> copied = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            copied.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return copied.isEmpty() ? null : Collections.unmodifiableMap(copied);
    }

    private static void requireOption(JsonNode capability, String key, String value) {
        if (value == null) return;
        JsonNode options = capability.path(key);
        if (options.isArray())
            for (JsonNode option : options) {
                if (option.isTextual() && value.equals(option.textValue())) return;
            }
        throw new ServiceException(
                Messages.get("error.application_core.storyboard.support.storyboard_video_advanced_options.7"));
    }

    private static String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
