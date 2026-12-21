package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelCapabilityResolver {

    public static final String KEY_SIZE_OPTIONS = "sizeOptions";

    public static final String KEY_DEFAULT_SIZE = "defaultSize";

    public static final String KEY_ASPECT_RATIO_OPTIONS = "aspectRatioOptions";

    public static final String KEY_DEFAULT_ASPECT_RATIO = "defaultAspectRatio";

    public static final String KEY_VIDEO_ASPECT_RATIO_MODE = "videoAspectRatioMode";

    public static final String VIDEO_ASPECT_RATIO_MODE_FOLLOW_INPUT = "FOLLOW_INPUT";

    private static final Pattern CONCRETE_ASPECT_RATIO =
            Pattern.compile("(?:0|[1-9]\\d*)(?:\\.\\d+)?:(?:0|[1-9]\\d*)(?:\\.\\d+)?");

    public static final String KEY_INPUT_ASPECT_RATIO_FIT = "inputAspectRatioFit";

    public static final String MSG_SIZE_UNSUPPORTED = "清晰度不支持";

    public static final String MSG_ASPECT_RATIO_UNSUPPORTED = "画面比例不支持";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ModelCapabilityResolver() {}

    public static String resolveSize(AiModelConfigVo modelConfig, String requested) {
        if (Objects.isNull(modelConfig)) {
            return StrUtil.trimToNull(requested);
        }
        JsonNode capability = parseCapability(modelConfig.getCapabilityJson());
        String fallback =
                StrUtil.blankToDefault(readText(capability, KEY_DEFAULT_SIZE), modelConfig.getDefaultSizeCode());
        return resolve(
                capability, modelConfig.getModelCode(), requested, KEY_SIZE_OPTIONS, fallback, MSG_SIZE_UNSUPPORTED);
    }

    public static String resolveAspectRatio(AiModelConfigVo modelConfig, String requested) {
        if (Objects.isNull(modelConfig)) {
            return StrUtil.trimToNull(requested);
        }
        JsonNode capability = parseCapability(modelConfig.getCapabilityJson());
        String fallback = StrUtil.blankToDefault(
                readText(capability, KEY_DEFAULT_ASPECT_RATIO), modelConfig.getDefaultAspectRatio());
        return resolve(
                capability,
                modelConfig.getModelCode(),
                requested,
                KEY_ASPECT_RATIO_OPTIONS,
                fallback,
                MSG_ASPECT_RATIO_UNSUPPORTED);
    }

    public static String resolveVideoAspectRatio(AiModelConfigVo modelConfig, String requested) {
        if (modelConfig != null
                && Boolean.FALSE.equals(modelConfig.getSupportsAspectRatio())
                && !isVideoAspectRatioFollowInput(modelConfig)) {
            if (StrUtil.isNotBlank(requested)) {
                log.info(Messages.get(
                        "log.application_core.media.util.model_capability_resolver.1",
                        modelConfig.getModelCode(),
                        requested));
                throw new ServiceException(MSG_ASPECT_RATIO_UNSUPPORTED);
            }
            return null;
        }
        if (!isVideoAspectRatioFollowInput(modelConfig)) {
            return resolveAspectRatio(modelConfig, requested);
        }
        String trimmed = StrUtil.trimToNull(requested);
        if (StrUtil.isBlank(trimmed)) {
            return resolveVideoProviderAspectRatio(modelConfig);
        }
        JsonNode capability = parseCapability(modelConfig.getCapabilityJson());
        String matched = matchOption(readOptions(capability, KEY_ASPECT_RATIO_OPTIONS), trimmed);
        if (Objects.nonNull(matched)) {
            return matched;
        }
        String providerValue = resolveVideoProviderAspectRatio(modelConfig);
        if (StrUtil.isNotBlank(providerValue) && normalize(providerValue).equals(normalize(trimmed))) {
            return providerValue;
        }
        String normalized = normalize(trimmed);
        if (isConcreteAspectRatio(normalized)) {
            return normalized;
        }
        log.info(Messages.get(
                "log.application_core.media.util.model_capability_resolver.2", modelConfig.getModelCode(), trimmed));
        throw new ServiceException(MSG_ASPECT_RATIO_UNSUPPORTED);
    }

    public static String resolveVideoAspectRatioForProjectDefault(AiModelConfigVo modelConfig, String projectDefault) {
        try {
            return resolveVideoAspectRatio(modelConfig, projectDefault);
        } catch (ServiceException ex) {
            if (!MSG_ASPECT_RATIO_UNSUPPORTED.equals(ex.getMessage())) {
                throw ex;
            }
            String fallback = resolveVideoAspectRatio(modelConfig, null);
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.3",
                    modelConfig == null ? null : modelConfig.getModelCode(),
                    projectDefault,
                    fallback));
            return fallback;
        }
    }

    public static String resolveVideoProviderAspectRatio(AiModelConfigVo modelConfig) {
        return resolveAspectRatio(modelConfig, null);
    }

    public static boolean isConcreteAspectRatio(String value) {
        String normalized = StrUtil.isBlank(value) ? null : normalize(value);
        if (StrUtil.isBlank(normalized)
                || !CONCRETE_ASPECT_RATIO.matcher(normalized).matches()) {
            return false;
        }
        String[] parts = normalized.split(":", -1);
        try {
            double width = Double.parseDouble(parts[0]);
            double height = Double.parseDouble(parts[1]);
            return width > 0D && height > 0D && Double.isFinite(width) && Double.isFinite(height);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public static boolean isVideoAspectRatioFollowInput(AiModelConfigVo modelConfig) {
        if (Objects.isNull(modelConfig)) {
            return false;
        }
        JsonNode capability = parseCapability(modelConfig.getCapabilityJson());
        if (Objects.isNull(capability)) {
            return false;
        }
        String mode = readText(capability, KEY_VIDEO_ASPECT_RATIO_MODE);
        if (StrUtil.isNotBlank(mode)) {
            return VIDEO_ASPECT_RATIO_MODE_FOLLOW_INPUT.equalsIgnoreCase(mode);
        }
        if (Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio())) {
            return false;
        }
        JsonNode sceneRules = capability.path("sceneRules");
        if (!sceneRules.isObject()) {
            return false;
        }
        for (JsonNode rule : sceneRules) {
            if (rule.path("aspectRatioFollowInput").asBoolean(false)) {
                return true;
            }
        }
        return false;
    }

    public static List<String> readImageSceneOptions(AiModelConfigVo modelConfig, String sceneCode, String optionsKey) {
        if (Objects.isNull(modelConfig)) {
            return List.of();
        }
        JsonNode capability = parseCapability(modelConfig.getCapabilityJson());
        if (Objects.isNull(capability)) {
            return List.of();
        }
        JsonNode sceneCapability = StrUtil.isBlank(sceneCode)
                ? null
                : capability.path("sceneRules").path(sceneCode);
        List<String> sceneOptions = readOptions(sceneCapability, optionsKey);
        return CollectionUtil.isNotEmpty(sceneOptions) ? sceneOptions : readOptions(capability, optionsKey);
    }

    public static String coerceImageSceneSize(AiModelConfigVo modelConfig, String sceneCode, String current) {
        return coerceImageSceneOption(
                modelConfig,
                sceneCode,
                current,
                KEY_SIZE_OPTIONS,
                KEY_DEFAULT_SIZE,
                Objects.isNull(modelConfig) ? null : modelConfig.getDefaultSizeCode());
    }

    public static String coerceImageSceneAspectRatio(AiModelConfigVo modelConfig, String sceneCode, String current) {
        return coerceImageSceneOption(
                modelConfig,
                sceneCode,
                current,
                KEY_ASPECT_RATIO_OPTIONS,
                KEY_DEFAULT_ASPECT_RATIO,
                Objects.isNull(modelConfig) ? null : modelConfig.getDefaultAspectRatio());
    }

    private static String coerceImageSceneOption(
            AiModelConfigVo modelConfig,
            String sceneCode,
            String current,
            String optionsKey,
            String defaultKey,
            String modelDefault) {
        if (Objects.isNull(modelConfig)) {
            return StrUtil.trimToNull(current);
        }
        JsonNode capability = parseCapability(modelConfig.getCapabilityJson());
        if (Objects.isNull(capability)) {
            return StrUtil.trimToNull(current);
        }
        JsonNode sceneCapability = StrUtil.isBlank(sceneCode)
                ? null
                : capability.path("sceneRules").path(sceneCode);
        List<String> options = readOptions(sceneCapability, optionsKey);
        if (CollectionUtil.isEmpty(options)) {
            options = readOptions(capability, optionsKey);
        }
        String matched = matchOption(options, current);
        if (Objects.nonNull(matched)) {
            return matched;
        }
        String fallback = StrUtil.blankToDefault(
                readText(sceneCapability, defaultKey),
                StrUtil.blankToDefault(readText(capability, defaultKey), modelDefault));
        if (CollectionUtil.isEmpty(options)) {
            return StrUtil.blankToDefault(current, fallback);
        }
        String matchedFallback = matchOption(options, fallback);
        String repaired = Objects.nonNull(matchedFallback) ? matchedFallback : options.get(0);
        if (StrUtil.isNotBlank(current)) {
            log.warn(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.4",
                    modelConfig.getModelCode(),
                    sceneCode,
                    optionsKey,
                    current,
                    repaired));
        }
        return repaired;
    }

    public static ImageSizeSpec resolveImageSpec(
            AiModelConfigVo modelConfig, String requestedSize, String requestedAspectRatio) {
        String size = resolveSize(modelConfig, requestedSize);
        JsonNode capability = Objects.isNull(modelConfig) ? null : parseCapability(modelConfig.getCapabilityJson());
        if (isExplicitPixelSize(size) && !supportsIndependentImageAspectRatio(modelConfig, capability)) {
            validatePixelSizeRatio(
                    size, requestedAspectRatio, Objects.isNull(modelConfig) ? null : modelConfig.getModelCode());
            return new ImageSizeSpec(size, null);
        }
        String aspectRatio = resolveAspectRatio(modelConfig, requestedAspectRatio);
        if (StrUtil.isNotBlank(requestedSize) || !isExplicitPixelSize(size)) {
            return new ImageSizeSpec(size, aspectRatio);
        }
        String modelCode = Objects.isNull(modelConfig) ? null : modelConfig.getModelCode();
        if (StrUtil.isNotBlank(requestedAspectRatio)) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.5", modelCode, size, aspectRatio));
            return new ImageSizeSpec(null, aspectRatio);
        }
        if (StrUtil.isNotBlank(aspectRatio)) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.6", modelCode, size, aspectRatio));
        }
        return new ImageSizeSpec(size, null);
    }

    public static boolean isExplicitPixelSize(String size) {
        return StrUtil.isNotBlank(size) && normalize(size).indexOf('x') >= 0;
    }

    private static boolean supportsIndependentImageAspectRatio(AiModelConfigVo modelConfig, JsonNode capability) {
        if (Objects.nonNull(modelConfig) && Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio())) {
            return true;
        }
        if (Objects.nonNull(modelConfig) && Boolean.FALSE.equals(modelConfig.getSupportsAspectRatio())) {
            return false;
        }
        if (Objects.nonNull(capability) && capability.has("supportsAspectRatio")) {
            return capability.path("supportsAspectRatio").asBoolean(false);
        }
        return true;
    }

    private static void validatePixelSizeRatio(String size, String requestedAspectRatio, String modelCode) {
        if (StrUtil.isBlank(requestedAspectRatio)) {
            return;
        }
        String normalizedSize = normalize(size);
        String normalizedRatio = normalize(requestedAspectRatio);
        if (!normalizedSize.matches("\\d{1,5}x\\d{1,5}") || !isConcreteAspectRatio(normalizedRatio)) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.7",
                    modelCode,
                    size,
                    requestedAspectRatio));
            throw new ServiceException(MSG_ASPECT_RATIO_UNSUPPORTED);
        }
        String[] dimensions = normalizedSize.split("x", -1);
        String[] ratio = normalizedRatio.split(":", -1);
        try {
            double sizeValue = Double.parseDouble(dimensions[0]) / Double.parseDouble(dimensions[1]);
            double ratioValue = Double.parseDouble(ratio[0]) / Double.parseDouble(ratio[1]);
            if (Math.abs(sizeValue - ratioValue) / ratioValue <= 0.01D) {
                return;
            }
        } catch (NumberFormatException ignored) {
        }
        log.info(Messages.get(
                "log.application_core.media.util.model_capability_resolver.8", modelCode, size, requestedAspectRatio));
        throw new ServiceException(MSG_ASPECT_RATIO_UNSUPPORTED);
    }

    public record ImageSizeSpec(String size, String aspectRatio) {}

    public static void validateImageOutputSelection(AiModelConfigVo model, String size, String ratio) {
        JsonNode capability = parseCapability(model.getCapabilityJson());
        if (capability == null)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.1"));
        boolean custom = capability.path("allowCustomWH").asBoolean(false);
        List<String> sizes = readOptions(capability, KEY_SIZE_OPTIONS);
        if (StrUtil.isBlank(size)
                || (matchOption(sizes, size) == null
                        && !(custom && normalize(size).matches("\\d{1,5}x\\d{1,5}")))) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.9", model.getModelCode(), size));
            throw new ServiceException(MSG_SIZE_UNSUPPORTED);
        }
        if (StrUtil.isBlank(ratio)) {
            log.info(
                    Messages.get("log.application_core.media.util.model_capability_resolver.10", model.getModelCode()));
            throw new ServiceException(MSG_ASPECT_RATIO_UNSUPPORTED);
        }
        if (isExplicitPixelSize(size) && !supportsIndependentImageAspectRatio(model, capability)) {
            validatePixelSizeRatio(size, ratio, model.getModelCode());
            ModelCapabilityValidator.validateImage(model, size, Map.of());
            return;
        }
        List<String> ratios = readOptions(capability, KEY_ASPECT_RATIO_OPTIONS);
        if ((!ratios.isEmpty() && matchOption(ratios, ratio) == null)
                || (ratios.isEmpty() && (!custom || !isConcreteAspectRatio(ratio)))) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.11", model.getModelCode(), ratio));
            throw new ServiceException(MSG_ASPECT_RATIO_UNSUPPORTED);
        }
        ModelCapabilityValidator.validateImage(model, size, Map.of("aspect_ratio", ratio));
    }

    private static String resolve(
            JsonNode capability,
            String modelCode,
            String requested,
            String optionsKey,
            String defaultValue,
            String errorMessage) {
        List<String> whitelist = readOptions(capability, optionsKey);
        if (StrUtil.isNotBlank(requested)) {
            String trimmed = requested.trim();
            if (CollectionUtil.isEmpty(whitelist)) {
                return trimmed;
            }
            String matched = matchOption(whitelist, trimmed);
            if (Objects.nonNull(matched)) {
                return matched;
            }
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.12",
                    modelCode,
                    optionsKey,
                    trimmed,
                    whitelist));
            throw new ServiceException(errorMessage);
        }
        if (StrUtil.isNotBlank(defaultValue)) {
            if (CollectionUtil.isEmpty(whitelist)) {
                return defaultValue.trim();
            }
            String matched = matchOption(whitelist, defaultValue);
            if (Objects.nonNull(matched)) {
                return matched;
            }
            log.warn(Messages.get(
                    "log.application_core.media.util.model_capability_resolver.13",
                    modelCode,
                    optionsKey,
                    defaultValue,
                    whitelist));
        }
        return CollectionUtil.isEmpty(whitelist) ? null : whitelist.get(0);
    }

    public static String matchOption(List<String> whitelist, String value) {
        if (StrUtil.isBlank(value) || CollectionUtil.isEmpty(whitelist)) {
            return null;
        }
        String normalized = normalize(value);
        for (String option : whitelist) {
            if (StrUtil.isNotBlank(option) && normalize(option).equals(normalized)) {
                return option.trim();
            }
        }
        return null;
    }

    public static String normalize(String value) {
        return value.trim()
                .toLowerCase(Locale.ROOT)
                .replace('*', 'x')
                .replace('×', 'x')
                .replace('：', ':')
                .replaceAll("\\s+", "");
    }

    public static JsonNode parseCapability(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(capabilityJson);
            return Objects.nonNull(root) && root.isObject() ? root : null;
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.media.util.model_capability_resolver.14", ex.getMessage()));
            return null;
        }
    }

    public static List<String> readOptions(JsonNode capability, String key) {
        List<String> result = new ArrayList<>();
        if (Objects.isNull(capability)) {
            return result;
        }
        JsonNode node = capability.get(key);
        if (Objects.isNull(node) || !node.isArray()) {
            return result;
        }
        for (JsonNode item : node) {
            if (item.isTextual() && StrUtil.isNotBlank(item.asText())) {
                result.add(item.asText());
            } else if (item.isNumber()) {
                result.add(item.asText());
            }
        }
        return result;
    }

    public static String readText(JsonNode capability, String key) {
        if (Objects.isNull(capability)) {
            return null;
        }
        JsonNode node = capability.get(key);
        return Objects.nonNull(node) && node.isTextual() ? StrUtil.trimToNull(node.asText()) : null;
    }
}
