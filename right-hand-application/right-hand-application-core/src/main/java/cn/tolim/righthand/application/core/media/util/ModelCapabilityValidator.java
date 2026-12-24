package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.provider.ReferenceAudioLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferenceAudioLimiter.ReferenceAudioCapability;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelCapabilityValidator {

    private static final String KEY_SIZE_OPTIONS = ModelCapabilityResolver.KEY_SIZE_OPTIONS;

    private static final String KEY_ASPECT_RATIO_OPTIONS = ModelCapabilityResolver.KEY_ASPECT_RATIO_OPTIONS;

    private static final String KEY_DURATION_OPTIONS = "durationOptions";

    private static final String KEY_MAX_PROMPT_CHARACTERS = "maxPromptCharacters";
    private static final String KEY_MAX_PROMPT_CHARACTERS_CJK = "maxPromptCharactersCjk";

    private static final String KEY_SUPPORTS_AUDIO = "supportsAudio";
    private static final String KEY_DEFAULT_AUDIO = "defaultAudio";

    private static final String OPTION_GENERATE_AUDIO = "generate_audio";

    private static final String[] OPTION_SIZE_KEYS = {"resolution", "imageSize", "size"};

    private static final String[] OPTION_RATIO_KEYS = {"aspect_ratio", "aspectRatio"};

    private ModelCapabilityValidator() {}

    public static void validatePrompt(AiModelConfigVo modelConfig, String prompt) {
        if (Objects.isNull(modelConfig) || StrUtil.isBlank(prompt)) {
            return;
        }
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        boolean cjk = containsCjk(prompt);
        JsonNode maxNode = capability == null
                ? null
                : capability.get(cjk ? KEY_MAX_PROMPT_CHARACTERS_CJK : KEY_MAX_PROMPT_CHARACTERS);
        if ((maxNode == null || !maxNode.isNumber()) && cjk && capability != null) {
            maxNode = capability.get(KEY_MAX_PROMPT_CHARACTERS);
        }
        if (maxNode == null || !maxNode.isNumber()) {
            return;
        }
        int max = (int) Math.floor(maxNode.doubleValue());
        if (max >= 0 && prompt.length() > max) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_validator.1",
                    modelConfig.getModelCode(),
                    cjk,
                    max,
                    prompt.length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
    }

    private static boolean containsCjk(String prompt) {
        return prompt.codePoints().anyMatch(codePoint -> {
            Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
            return script == Character.UnicodeScript.HAN
                    || script == Character.UnicodeScript.HIRAGANA
                    || script == Character.UnicodeScript.KATAKANA
                    || script == Character.UnicodeScript.HANGUL;
        });
    }

    public static void validateImage(AiModelConfigVo modelConfig, String size, Map<String, Object> options) {
        if (Objects.isNull(modelConfig)) {
            return;
        }
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        if (Objects.isNull(capability)) {
            return;
        }
        String effectiveSize = StrUtil.isNotBlank(size) ? size : readFirstText(options, OPTION_SIZE_KEYS);
        if (!allowCustomPixelSize(capability, null, effectiveSize)) {
            validateOption(
                    capability,
                    KEY_SIZE_OPTIONS,
                    effectiveSize,
                    modelConfig.getModelCode(),
                    ModelCapabilityResolver.MSG_SIZE_UNSUPPORTED);
        }
        String ratio = readFirstText(options, OPTION_RATIO_KEYS);
        validateOption(
                capability,
                KEY_ASPECT_RATIO_OPTIONS,
                ratio,
                modelConfig.getModelCode(),
                ModelCapabilityResolver.MSG_ASPECT_RATIO_UNSUPPORTED);
    }

    public static void validateImage(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        if (Objects.isNull(modelConfig) || Objects.isNull(request)) {
            return;
        }
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        if (Objects.isNull(capability)) {
            return;
        }
        Map<String, Object> options = request.getOptions();
        String sceneCode = resolveImageScene(request);
        JsonNode sceneCapability = capability.path("sceneRules").path(sceneCode);
        String effectiveSize =
                StrUtil.isNotBlank(request.getSize()) ? request.getSize() : readFirstText(options, OPTION_SIZE_KEYS);
        if (!allowCustomPixelSize(capability, sceneCapability, effectiveSize)) {
            validateSceneOption(
                    capability,
                    sceneCapability,
                    KEY_SIZE_OPTIONS,
                    effectiveSize,
                    modelConfig.getModelCode(),
                    sceneCode,
                    ModelCapabilityResolver.MSG_SIZE_UNSUPPORTED);
        }
        validateOutputDimensions(capability, sceneCapability, effectiveSize, modelConfig.getModelCode());
        String ratio = readFirstText(options, OPTION_RATIO_KEYS);
        validateSceneOption(
                capability,
                sceneCapability,
                KEY_ASPECT_RATIO_OPTIONS,
                ratio,
                modelConfig.getModelCode(),
                sceneCode,
                ModelCapabilityResolver.MSG_ASPECT_RATIO_UNSUPPORTED);
    }

    /** Provider capability explicitly enables a custom W×H size in addition to its size presets. */
    private static boolean allowCustomPixelSize(JsonNode capability, JsonNode sceneCapability, String size) {
        if (StrUtil.isBlank(size)) return false;
        boolean enabled = capability != null && capability.path("allowCustomWH").asBoolean(false);
        if (!enabled && sceneCapability != null)
            enabled = sceneCapability.path("allowCustomWH").asBoolean(false);
        if (!enabled) return false;
        String normalized = size.trim().replace('×', 'x').replace('*', 'x').replace('X', 'x');
        return normalized.matches("\\d{1,5}\\s*x\\s*\\d{1,5}");
    }

    private static void validateOutputDimensions(
            JsonNode capability, JsonNode sceneCapability, String size, String modelCode) {
        if (StrUtil.isBlank(size)) return;
        String normalized = size.trim().replace('×', 'x').replace('*', 'x').replace('X', 'x');
        if (!normalized.matches("\\d{1,5}x\\d{1,5}")) return;
        String[] dimensions = normalized.split("x", 2);
        long pixels;
        long width;
        long height;
        try {
            width = Long.parseLong(dimensions[0]);
            height = Long.parseLong(dimensions[1]);
            pixels = Math.multiplyExact(width, height);
        } catch (NumberFormatException | ArithmeticException exception) {
            log.info(Messages.get("log.application_core.media.util.model_capability_validator.2", modelCode, size));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.billing.enums.billing_constants.1"));
        }
        BigDecimal minimum = scopedNumber(sceneCapability, capability, "minOutputPixels");
        BigDecimal maximum = scopedNumber(sceneCapability, capability, "maxOutputPixels");
        BigDecimal actual = BigDecimal.valueOf(pixels);
        if ((minimum != null && actual.compareTo(minimum) < 0) || (maximum != null && actual.compareTo(maximum) > 0)) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_validator.3",
                    modelCode,
                    minimum,
                    maximum,
                    pixels));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.tokendance.provider.image.token_dance_ark_image_strategy.16"));
        }
        BigDecimal minimumRatio = scopedNumber(sceneCapability, capability, "minOutputAspectRatio");
        BigDecimal maximumRatio = scopedNumber(sceneCapability, capability, "maxOutputAspectRatio");
        BigDecimal actualRatio =
                BigDecimal.valueOf(width).divide(BigDecimal.valueOf(height), 12, java.math.RoundingMode.HALF_UP);
        if ((minimumRatio != null && actualRatio.compareTo(minimumRatio) < 0)
                || (maximumRatio != null && actualRatio.compareTo(maximumRatio) > 0)) {
            log.info(
                    "Image output aspect ratio exceeds model capability: modelCode={}, min={}, max={}, actual={}",
                    modelCode,
                    minimumRatio,
                    maximumRatio,
                    actualRatio);
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.media.util.model_capability_validator.1"));
        }
    }

    private static BigDecimal scopedNumber(JsonNode scoped, JsonNode root, String name) {
        BigDecimal value = number(scoped, name);
        return value != null ? value : number(root, name);
    }

    private static BigDecimal number(JsonNode root, String name) {
        JsonNode value = root == null ? null : root.get(name);
        return value != null && value.isNumber() ? value.decimalValue() : null;
    }

    public static void normalizeImageAspectRatio(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        if (Objects.isNull(modelConfig)
                || Objects.isNull(request)
                || Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio())
                || "tokendance".equalsIgnoreCase(modelConfig.getProviderCode())) {
            return;
        }
        Map<String, Object> options = mutableOptions(request.getOptions());
        request.setOptions(options);
        Object removed = removeAspectRatioOptions(options);
        if (Objects.nonNull(removed)) {
            log.warn(Messages.get(
                    "log.application_core.media.util.model_capability_validator.4",
                    modelConfig.getModelCode(),
                    removed));
        }
    }

    public static void normalizeVideoAspectRatio(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (Objects.isNull(modelConfig) || Objects.isNull(request)) {
            return;
        }
        if ("tokendance".equalsIgnoreCase(modelConfig.getProviderCode())) return;
        boolean followInput = ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig);
        if (Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio()) && !followInput) {
            return;
        }
        Map<String, Object> options = mutableOptions(request.getOptions());
        request.setOptions(options);
        Object removed = removeAspectRatioOptions(options);
        if (followInput) {
            if (StrUtil.isBlank(request.getAspectRatio()) && Objects.nonNull(removed)) {
                request.setAspectRatio(String.valueOf(removed).trim());
            }
            return;
        }
        if (Boolean.FALSE.equals(modelConfig.getSupportsAspectRatio())
                && (StrUtil.isNotBlank(request.getAspectRatio()) || Objects.nonNull(removed))) {
            log.info(Messages.get(
                    "log.application_core.media.util.model_capability_validator.5",
                    modelConfig.getModelCode(),
                    StrUtil.blankToDefault(request.getAspectRatio(), Objects.toString(removed, null))));
            throw new ServiceException(ModelCapabilityResolver.MSG_ASPECT_RATIO_UNSUPPORTED);
        }
        if (StrUtil.isNotBlank(request.getAspectRatio())) {
            removed = request.getAspectRatio();
            request.setAspectRatio(null);
        }
        if (Objects.nonNull(removed)) {
            log.warn(Messages.get(
                    "log.application_core.media.util.model_capability_validator.6",
                    modelConfig.getModelCode(),
                    removed));
        }
    }

    private static Object removeAspectRatioOptions(Map<String, Object> options) {
        if (Objects.isNull(options) || options.isEmpty()) {
            return null;
        }
        Object removed = null;
        for (String key : OPTION_RATIO_KEYS) {
            Object value = options.remove(key);
            if (Objects.nonNull(value)) {
                removed = value;
            }
        }
        return removed;
    }

    private static Map<String, Object> mutableOptions(Map<String, Object> options) {
        return Objects.isNull(options) ? null : new LinkedHashMap<>(options);
    }

    public static void validateVideo(
            AiModelConfigVo modelConfig, Integer durationSeconds, String aspectRatio, Map<String, Object> options) {
        if (Objects.isNull(modelConfig)) {
            return;
        }
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        if (Objects.isNull(capability)) {
            return;
        }
        String resolution = readFirstText(options, OPTION_SIZE_KEYS);
        validateOption(
                capability,
                KEY_SIZE_OPTIONS,
                resolution,
                modelConfig.getModelCode(),
                ModelCapabilityResolver.MSG_SIZE_UNSUPPORTED);
        String ratio = StrUtil.isNotBlank(aspectRatio) ? aspectRatio : readFirstText(options, OPTION_RATIO_KEYS);
        if (ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig)) {
            if (StrUtil.isNotBlank(ratio)) {
                ModelCapabilityResolver.resolveVideoAspectRatio(modelConfig, ratio);
            }
        } else {
            validateOption(
                    capability,
                    KEY_ASPECT_RATIO_OPTIONS,
                    ratio,
                    modelConfig.getModelCode(),
                    ModelCapabilityResolver.MSG_ASPECT_RATIO_UNSUPPORTED);
        }
        validateDuration(capability, durationSeconds, modelConfig.getModelCode());
    }

    public static void normalizeAndValidateVideoAudio(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (Objects.isNull(modelConfig) || Objects.isNull(request)) {
            return;
        }
        if (isLipSyncRequest(modelConfig, request)) {
            return;
        }
        Boolean audio = request.getAudio();
        Map<String, Object> options = request.getOptions();
        if (Objects.isNull(audio) && Objects.nonNull(options) && options.containsKey(OPTION_GENERATE_AUDIO)) {
            audio = parseBooleanOption(options.get(OPTION_GENERATE_AUDIO));
            request.setAudio(audio);
        }
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        boolean supportsAudio =
                capability != null && capability.path(KEY_SUPPORTS_AUDIO).asBoolean(false);
        if (Objects.isNull(audio) && supportsAudio) {
            JsonNode configuredDefault = capability.get(KEY_DEFAULT_AUDIO);
            audio = configuredDefault != null && configuredDefault.isBoolean()
                    ? configuredDefault.asBoolean()
                    : Boolean.TRUE;
            request.setAudio(audio);
        }
        if (Objects.isNull(audio)) {
            return;
        }
        options = Objects.isNull(options) ? new LinkedHashMap<>() : new LinkedHashMap<>(options);
        request.setOptions(options);
        options.put(OPTION_GENERATE_AUDIO, audio);

        if (!supportsAudio) {
            if (Boolean.TRUE.equals(audio)) {
                log.info(Messages.get(
                        "log.application_core.media.util.model_capability_validator.7",
                        modelConfig.getModelCode(),
                        audio));
                throw TaskErrorPresentation.fromCode(
                        TaskErrorCode.USER_INPUT_INVALID,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.19"));
            }
            request.setAudio(null);
            options.remove(OPTION_GENERATE_AUDIO);
        }
    }

    public static void normalizeAndValidateReferenceAudios(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (Objects.isNull(modelConfig) || Objects.isNull(request) || isLipSyncRequest(modelConfig, request)) {
            return;
        }
        List<ReferenceAudioInput> audios = request.getReferenceAudios();
        ReferenceAudioCapability capability = ReferenceAudioLimiter.readCapability(modelConfig);
        if (CollectionUtil.isEmpty(audios)) {
            if (capability.isRequired()) {
                throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_INVALID, "请上传参考音频");
            }
            return;
        }
        if (capability.isIncomplete()) {
            log.warn(Messages.get(
                    "log.application_core.media.util.model_capability_validator.8",
                    modelConfig.getModelCode(),
                    capability.getMaxCount(),
                    capability.getFormats()));
        }
        if (!capability.isUsable()) {
            dropAllReferenceAudios(modelConfig, request, "模型不支持参考音频", "能力未开启");
            return;
        }
        if (capability.isGeneratedAudioRequired() && !Boolean.TRUE.equals(request.getAudio())) {
            dropAllReferenceAudios(modelConfig, request, "请开启视频声音", "音画同出未开启");
            return;
        }
        java.math.BigDecimal maxTotalDurationMs =
                capability.getMaxTotalDurationSeconds().multiply(java.math.BigDecimal.valueOf(1000));
        long totalDurationMs = 0L;
        Set<String> seenUrls = new LinkedHashSet<>();
        List<ReferenceAudioInput> accepted = new ArrayList<>();
        for (ReferenceAudioInput audio : audios) {
            if (Objects.isNull(audio)) {
                throw TaskErrorPresentation.fromCode(
                        TaskErrorCode.USER_INPUT_INVALID,
                        Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.16"));
            }
            String reason = resolveRejectReason(capability, audio);
            if (StrUtil.isNotBlank(reason)) {
                rejectReferenceAudio(modelConfig, audio, reason);
                continue;
            }
            if (!seenUrls.add(audio.getSampleUrl())) {
                log.warn(Messages.get(
                        "log.application_core.media.util.model_capability_validator.9",
                        modelConfig.getModelCode(),
                        audio.getName()));
                continue;
            }
            long effectiveMs =
                    capability.effectiveDurationMs(audio.getDurationMs()).longValue();
            if (maxTotalDurationMs.signum() > 0
                    && java.math.BigDecimal.valueOf(totalDurationMs + effectiveMs)
                                    .compareTo(maxTotalDurationMs)
                            > 0) {
                seenUrls.remove(audio.getSampleUrl());
                rejectReferenceAudio(
                        modelConfig,
                        audio,
                        Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.7"));
                continue;
            }
            totalDurationMs += effectiveMs;
            accepted.add(audio);
        }
        request.setReferenceAudios(ReferenceAudioLimiter.limit(accepted, modelConfig, modelConfig.getModelCode()));
    }

    private static String resolveRejectReason(ReferenceAudioCapability capability, ReferenceAudioInput audio) {
        if (!isHttpUrl(audio.getSampleUrl())) {
            return "URL无效";
        }
        if (!capability.acceptsFormat(audio.getFormat())) {
            return "格式:" + StrUtil.nullToDefault(audio.getFormat(), "空");
        }
        if (!capability.acceptsDuration(audio.getDurationMs())) {
            return "时长:" + audio.getDurationMs();
        }
        if (!capability.acceptsFileSize(audio.getFileSize())) {
            return "大小:" + audio.getFileSize();
        }
        return null;
    }

    private static void rejectReferenceAudio(AiModelConfigVo modelConfig, ReferenceAudioInput audio, String reason) {
        String message = reason.startsWith("格式")
                ? "参考音频格式不符"
                : reason.startsWith("大小")
                        ? "参考音频文件过大"
                        : (reason.startsWith("时长") || reason.startsWith("总时长")) ? "参考音频时长不符" : "参考音频不可用";
        log.info(Messages.get(
                "log.application_core.media.util.model_capability_validator.10",
                modelConfig.getModelCode(),
                reason,
                audio.getSourceType(),
                audio.getAudioRecordId(),
                audio.getReferenceAudioId()));
        throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_INVALID, message);
    }

    private static void dropAllReferenceAudios(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, String message, String reason) {
        List<ReferenceAudioInput> audios = request.getReferenceAudios();
        log.info(Messages.get(
                "log.application_core.media.util.model_capability_validator.11",
                modelConfig.getModelCode(),
                reason,
                audios.size()));
        throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_INVALID, message);
    }

    private static boolean isHttpUrl(String value) {
        if (StrUtil.isBlank(value) || value.startsWith("data:")) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && StrUtil.isNotBlank(uri.getHost());
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static boolean isLipSyncRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (modelConfig != null
                && ("lip_sync".equalsIgnoreCase(modelConfig.getGenerateMode())
                        || "lip_sync".equalsIgnoreCase(modelConfig.getCapabilityCode()))) {
            return true;
        }
        if (request != null && "lip_sync".equalsIgnoreCase(request.getCapabilityCode())) {
            return true;
        }
        if (request == null) {
            return false;
        }
        Map<String, Object> options = request.getOptions();
        if (Objects.isNull(options) || options.isEmpty()) {
            return false;
        }
        return options.containsKey("video_url")
                && (options.containsKey("audio_url") || StrUtil.isNotBlank(request.getPrompt()));
    }

    private static Boolean parseBooleanOption(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof String s && StrUtil.isNotBlank(s)) {
            return Boolean.parseBoolean(s.trim());
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        return null;
    }

    private static void validateOption(
            JsonNode capability, String whitelistKey, String value, String modelCode, String errorMessage) {
        if (StrUtil.isBlank(value)) {
            return;
        }
        if (customImageSize(capability, whitelistKey, value)) return;
        List<String> whitelist = ModelCapabilityResolver.readOptions(capability, whitelistKey);
        if (CollectionUtil.isEmpty(whitelist)) {
            return;
        }
        if (Objects.nonNull(ModelCapabilityResolver.matchOption(whitelist, value))) {
            return;
        }
        log.info(Messages.get(
                "log.application_core.media.util.model_capability_validator.12",
                modelCode,
                whitelistKey,
                value,
                whitelist));
        throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_INVALID, errorMessage);
    }

    private static void validateSceneOption(
            JsonNode capability,
            JsonNode sceneCapability,
            String whitelistKey,
            String value,
            String modelCode,
            String sceneCode,
            String errorMessage) {
        if (StrUtil.isBlank(value)) {
            return;
        }
        JsonNode sizeRules = sceneCapability.has("allowCustomWH") ? sceneCapability : capability;
        if (customImageSize(sizeRules, whitelistKey, value)) return;
        List<String> whitelist = ModelCapabilityResolver.readOptions(sceneCapability, whitelistKey);
        if (CollectionUtil.isEmpty(whitelist)) {
            whitelist = ModelCapabilityResolver.readOptions(capability, whitelistKey);
        }
        if (CollectionUtil.isEmpty(whitelist)
                || Objects.nonNull(ModelCapabilityResolver.matchOption(whitelist, value))) {
            return;
        }
        log.info(Messages.get(
                "log.application_core.media.util.model_capability_validator.13",
                modelCode,
                sceneCode,
                whitelistKey,
                value,
                whitelist));
        throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_INVALID, errorMessage);
    }

    private static boolean customImageSize(JsonNode capability, String key, String value) {
        return KEY_SIZE_OPTIONS.equals(key)
                && capability != null
                && capability.path("allowCustomWH").asBoolean(false)
                && ModelCapabilityResolver.normalize(value).matches("\\d{1,5}x\\d{1,5}");
    }

    private static String resolveImageScene(MediaImageGenerateRequest request) {
        Map<String, Object> options = request.getOptions();
        if (options != null && Boolean.parseBoolean(String.valueOf(options.get("enable_sequential")))) {
            return "sequentialImage";
        }
        if (StrUtil.isNotBlank(request.getReferenceImageUrl())
                || containsNonEmptyList(options, "referenceImages")
                || containsNonEmptyList(options, "images")) {
            return "imageToImage";
        }
        return "textToImage";
    }

    private static boolean containsNonEmptyList(Map<String, Object> options, String key) {
        return options != null && options.get(key) instanceof List<?> list && !list.isEmpty();
    }

    private static void validateDuration(JsonNode capability, Integer durationSeconds, String modelCode) {
        if (Objects.isNull(durationSeconds)) {
            return;
        }
        JsonNode node = capability.get(KEY_DURATION_OPTIONS);
        if (Objects.isNull(node) || !node.isArray() || node.isEmpty()) {
            return;
        }
        for (JsonNode item : node) {
            if (item.isNumber() && item.intValue() == durationSeconds) {
                return;
            }
        }
        log.info(Messages.get(
                "log.application_core.media.util.model_capability_validator.14", modelCode, durationSeconds, node));
        throw TaskErrorPresentation.fromCode(
                TaskErrorCode.USER_INPUT_INVALID,
                Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.4"));
    }

    private static String readFirstText(Map<String, Object> options, String[] keys) {
        if (Objects.isNull(options) || options.isEmpty()) {
            return null;
        }
        for (String key : keys) {
            Object value = options.get(key);
            if (value instanceof String && StrUtil.isNotBlank((String) value)) {
                return (String) value;
            }
        }
        return null;
    }
}
