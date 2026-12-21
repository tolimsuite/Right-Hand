package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class ModelRequestParameters {
    private static final List<String> VIDEO_AUDIO_PATHS = List.of("audio", "options.generate_audio", "options.audio");
    private static final Map<String, Set<String>> ROOTS = Map.of(
            "text",
                    Set.of(
                            "prompt",
                            "messages",
                            "options",
                            "reasoningEnabled",
                            "reasoningLevel",
                            "reasoningBudgetTokens",
                            "includeReasoning"),
            "image",
                    Set.of(
                            "prompt",
                            "size",
                            "negativePrompt",
                            "referenceImageUrl",
                            "maskImageUrl",
                            "maskEncoding",
                            "targetWidth",
                            "targetHeight",
                            "sourceX",
                            "sourceY",
                            "brightness",
                            "colorTemperature",
                            "keyLightAzimuth",
                            "keyLightElevation",
                            "rimLightEnabled",
                            "rimLightAzimuth",
                            "rimLightElevation",
                            "options",
                            "expectedImageCount"),
            "video",
                    Set.of(
                            "prompt",
                            "imageUrl",
                            "durationSeconds",
                            "aspectRatio",
                            "options",
                            "audio",
                            "bgm",
                            "audioType",
                            "voiceId",
                            "referenceAudios",
                            "referenceVideoRecordIds"),
            "audio",
                    Set.of(
                            "ttsText",
                            "voiceCode",
                            "language",
                            "emotion",
                            "emotionScale",
                            "speechRate",
                            "loudnessRate",
                            "pitch",
                            "audioFormat",
                            "sampleRate",
                            "enableTimestamp",
                            "options"));

    private ModelRequestParameters() {}

    public static void normalizeAliases(
            String modelType, ModelCapabilityDefinition definition, Map<String, Object> parameters) {
        Map<String, ModelParameter> fields = new LinkedHashMap<>();
        collect(definition.getParameters(), "", fields);
        if ("image".equals(modelType)) {
            alias(fields, parameters, "options.aspectRatio", "options.aspect_ratio");
            alias(fields, parameters, "size", "options.size");
            Object resolution = ModelParameterValidator.read(parameters, "options.resolution");
            if ("image_upscale".equals(definition.getGenerateMode())
                    && resolution instanceof String pixels
                    && pixels.matches("[1-9][0-9]{0,4}x[1-9][0-9]{0,4}")) {
                alias(fields, parameters, "size", "options.resolution");
            }
        }
        if ("video".equals(modelType)) {
            alias(fields, parameters, "options.resolution", "options.size");
            if ("video_enhance".equals(definition.getGenerateMode()))
                alias(fields, parameters, "options.resolution", "options.targetResolution");
            for (String target : VIDEO_AUDIO_PATHS) {
                for (String source : VIDEO_AUDIO_PATHS) {
                    if (!target.equals(source)) alias(fields, parameters, target, source);
                }
            }
        }
        for (String path : Set.of(
                "size",
                "aspectRatio",
                "options.aspectRatio",
                "options.aspect_ratio",
                "options.size",
                "options.resolution")) {
            var field = fields.get(path);
            Object value = ModelParameterValidator.read(parameters, path);
            if (field == null || !(value instanceof String text) || field.getChoices() == null) continue;
            var choices = field.getChoices().stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .toList();
            String matched = ModelCapabilityResolver.matchOption(choices, text);
            if (matched != null) ModelParameterValidator.write(parameters, path, matched);
        }
    }

    public static boolean writeDeclaredVideoAudio(
            ModelCapabilityDefinition definition, Map<String, Object> parameters, Boolean value) {
        if (definition == null || parameters == null || value == null)
            throw new IllegalArgumentException("Video audio choice is required");
        Map<String, ModelParameter> fields = new LinkedHashMap<>();
        collect(definition.getParameters(), "", fields);
        List<String> declared =
                VIDEO_AUDIO_PATHS.stream().filter(fields::containsKey).toList();
        for (String path : declared) {
            Object existing = ModelParameterValidator.read(parameters, path);
            if (existing != null && !Objects.equals(existing, value))
                throw new ServiceException(
                        Messages.get("error.application_core.model.definition.model_request_parameters.1"));
        }
        for (String path : declared) ModelParameterValidator.write(parameters, path, value);
        return !declared.isEmpty();
    }

    public static String declaredVideoAudioPath(List<ModelParameter> parameters) {
        Map<String, ModelParameter> fields = new LinkedHashMap<>();
        collect(parameters, "", fields);
        return VIDEO_AUDIO_PATHS.stream()
                .filter(fields::containsKey)
                .findFirst()
                .orElse(null);
    }

    private static void alias(
            Map<String, ModelParameter> fields, Map<String, Object> parameters, String target, String source) {
        if (!fields.containsKey(target)) return;
        Object value = ModelParameterValidator.read(parameters, source);
        Object existing = ModelParameterValidator.read(parameters, target);
        if (value == null) return;
        if (existing != null
                && !Objects.equals(existing, value)
                && !(existing instanceof String left
                        && value instanceof String right
                        && ModelCapabilityResolver.normalize(left).equals(ModelCapabilityResolver.normalize(right))))
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_request_parameters.1"));
        if (existing == null) ModelParameterValidator.write(parameters, target, value);
    }

    private static void collect(List<ModelParameter> parameters, String prefix, Map<String, ModelParameter> fields) {
        if (parameters == null) return;
        for (var field : parameters) {
            fields.put(prefix + field.getName(), field);
            collect(field.getProperties(), prefix + field.getName() + ".", fields);
        }
    }

    public static void validate(String modelType, ModelCapabilityDefinition definition) {
        Set<String> allowed = ROOTS.getOrDefault(modelType, Set.of());
        if (definition.getParameters() == null) return;
        for (var parameter : definition.getParameters()) {
            if (!allowed.contains(parameter.getName()))
                throw new ServiceException(
                        Messages.get("error.application_core.model.definition.model_request_parameters.2"));
            Class<?> requestType = switch (modelType) {
                case "text" -> MediaTextGenerateRequest.class;
                case "image" -> MediaImageGenerateRequest.class;
                case "video" -> MediaVideoGenerateRequest.class;
                default -> MediaAudioGenerateRequest.class;
            };
            try {
                Class<?> type =
                        requestType.getDeclaredField(parameter.getName()).getType();
                String expected = Map.class.isAssignableFrom(type)
                        ? "object"
                        : List.class.isAssignableFrom(type)
                                ? "array"
                                : type == Boolean.class || type == boolean.class
                                        ? "boolean"
                                        : type == Integer.class || type == Long.class ? "integer" : "string";
                if (!expected.equals(parameter.getType()))
                    throw new ServiceException(
                            Messages.get("error.application_core.model.definition.model_request_parameters.3"));
            } catch (NoSuchFieldException ex) {
                throw new ServiceException(
                        Messages.get("error.application_core.model.definition.model_request_parameters.4"));
            }
        }
    }
}
