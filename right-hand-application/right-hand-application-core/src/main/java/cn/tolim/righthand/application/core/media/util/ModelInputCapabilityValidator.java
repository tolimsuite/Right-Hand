package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelInputCapabilityValidator {

    private static final String KEY_REQUIRED_INPUTS = "requiredInputs";
    private static final String KEY_REQUIRED_ANY_OF = "requiredAnyOf";
    private static final String KEY_ALLOWED_INPUTS = "allowedInputs";
    private static final String KEY_ALLOWED_SCENES = "allowedScenes";
    private static final String[] IMAGE_LIST_KEYS = {
        "referenceImages", "images", "keyImages", "key_images", "image_settings", "imageSettings"
    };
    private static final String[] VIDEO_SINGLE_KEYS = {
        "featureVideoUrl", "referenceVideoUrl", "baseVideoUrl", "inputVideoUrl", "videoUrl", "video_url"
    };
    private static final String[] VIDEO_LIST_KEYS = {"referenceVideos", "videos"};
    private static final String[] LAST_FRAME_KEYS = {"lastFrameImageUrl", "endImageUrl", "end_image_url"};

    private ModelInputCapabilityValidator() {}

    public static String imageScene(AiModelConfigVo model, MediaImageGenerateRequest request) {
        return resolveImageScene(model, request, imageInputs(request));
    }

    public static String videoScene(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        return MediaGenerationSceneResolver.resolveVideo(model, request).capabilityScene();
    }

    public static void validateRawImageInputs(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        if (modelConfig == null || request == null || !hasRawImageInput(request)) {
            return;
        }
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        if (Integer.valueOf(0).equals(configuredInteger(capability, "maxReferenceImages"))) {
            reject(
                    modelConfig,
                    "raw",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.1"),
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.10"));
        }
        if (Boolean.FALSE.equals(modelConfig.getSupportsImageInput())) {
            reject(
                    modelConfig,
                    "raw",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.1"),
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.10"));
        }
    }

    public static void validateRawVideoInputs(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (modelConfig == null || request == null) {
            return;
        }
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        Map<String, Object> options = request.getOptions();
        boolean hasLastFrame = StrUtil.isNotBlank(firstText(options, LAST_FRAME_KEYS));
        if (hasLastFrame && Boolean.FALSE.equals(modelConfig.getSupportsLastFrame())) {
            reject(
                    modelConfig,
                    "raw",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.2"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.3"));
        }
        boolean firstFrameSemantic = isFirstFrameSemantic(modelConfig, capability, hasLastFrame);
        if (firstFrameSemantic
                && StrUtil.isNotBlank(request.getImageUrl())
                && Boolean.FALSE.equals(modelConfig.getSupportsFirstFrame())) {
            reject(
                    modelConfig,
                    "raw",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.4"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.5"));
        }
        boolean rawImages = hasRawVideoImageInput(request);
        if (rawImages
                && (Integer.valueOf(0).equals(configuredInteger(capability, "maxReferenceImages"))
                        || Boolean.FALSE.equals(modelConfig.getSupportsImageInput()))) {
            reject(
                    modelConfig,
                    "raw",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.1"),
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.10"));
        }
        boolean lipSync = isLipSyncRequest(modelConfig, request);
        boolean rawVideos = hasRawVideoInput(options, false);
        boolean rawReferenceVideos = hasRawVideoInput(options, lipSync);
        JsonNode supportsVideo = capability == null ? null : capability.get("supportsVideoInput");
        boolean videoForbidden = supportsVideo != null && supportsVideo.isBoolean() && !supportsVideo.asBoolean();
        if ((rawVideos && videoForbidden)
                || (rawReferenceVideos
                        && Integer.valueOf(0).equals(configuredInteger(capability, "maxReferenceVideos")))) {
            reject(
                    modelConfig,
                    "raw",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.6"),
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.17"));
        }
    }

    public static void normalizeAndValidateImage(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        normalizeAndValidateImage(modelConfig, request, false);
    }

    public static void normalizeAndValidatePlannedImage(
            AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        normalizeAndValidateImage(modelConfig, request, true);
    }

    private static void normalizeAndValidateImage(
            AiModelConfigVo modelConfig, MediaImageGenerateRequest request, boolean planned) {
        if (modelConfig == null || request == null) {
            return;
        }
        normalizeImageOutputCount(modelConfig, request);
        JsonNode capability = capabilityOrMissing(modelConfig);
        validateImageSizeCapability(modelConfig, request, capability);
        InputState inputs = imageInputs(request);
        if (planned && !inputs.text()) {
            inputs = new InputState(
                    true,
                    inputs.firstFrame(),
                    inputs.lastFrame(),
                    inputs.imageCount(),
                    inputs.videoCount(),
                    inputs.audioCount(),
                    inputs.referenceImageCount(),
                    inputs.referenceVideoCount(),
                    inputs.referenceAudioCount());
        }
        validateTextCapability(modelConfig, inputs.text());
        validateRule(modelConfig, inputs, capability, "root");
        String scene = resolveImageScene(modelConfig, request, inputs);
        validateScene(modelConfig, capability, scene);
        JsonNode sceneRule = capability.path("sceneRules").path(scene);
        validateRule(modelConfig, inputs, sceneRule, "scene");
        validateDefaultInputRequirement(modelConfig, inputs, capability, sceneRule, scene);
    }

    public static void validateVideo(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        validateVideo(modelConfig, request, false, true);
    }

    public static void validatePlannedVideo(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        validateVideo(modelConfig, request, true, true);
    }

    public static void validateVideoQuote(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, boolean planned) {
        validateVideo(modelConfig, request, planned, false);
    }

    private static void validateVideo(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, boolean planned, boolean verifyMetadata) {
        if (modelConfig == null || request == null) {
            return;
        }
        JsonNode capability = capabilityOrMissing(modelConfig);
        validateVideoParameterCapabilities(modelConfig, request);
        InputState inputs = videoInputs(modelConfig, capability, request);
        if (planned && !inputs.text()) {
            inputs = new InputState(
                    true,
                    inputs.firstFrame(),
                    inputs.lastFrame(),
                    inputs.imageCount(),
                    inputs.videoCount(),
                    inputs.audioCount(),
                    inputs.referenceImageCount(),
                    inputs.referenceVideoCount(),
                    inputs.referenceAudioCount());
        }
        validateTextCapability(modelConfig, inputs.text());
        validateMinimum(capability, "minReferenceVideos", inputs.videoCount(), "至少传%d个视频");
        validateMinimum(capability, "minReferenceAudios", inputs.audioCount(), "至少传%d个音频");
        if (capability.path("referenceAudioRequiresVisualInput").asBoolean(false)
                && inputs.audioCount() > 0
                && inputs.imageCount() == 0
                && inputs.videoCount() == 0) {
            reject(
                    modelConfig,
                    "root",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.7"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.8"));
        }
        ReferenceVideoCapabilityValidator.validate(request, capability, verifyMetadata);
        validateRule(modelConfig, inputs, capability, "root");
        String scene =
                MediaGenerationSceneResolver.resolveVideo(modelConfig, request).capabilityScene();
        validateScene(modelConfig, capability, scene);
        JsonNode sceneRule = capability.path("sceneRules").path(scene);
        validateRule(modelConfig, inputs, sceneRule, "scene");
        ReferenceVideoCapabilityValidator.validate(request, sceneRule, verifyMetadata);
        validateDefaultInputRequirement(modelConfig, inputs, capability, sceneRule, scene);
    }

    private static void normalizeImageOutputCount(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        Integer requested = request.getExpectedImageCount();
        Object optionCount =
                request.getOptions() == null ? null : request.getOptions().get("n");
        if (requested == null && optionCount != null) {
            requested = parseInteger(optionCount);
            if (requested == null)
                throw TaskErrorPresentation.fromCode(
                        TaskErrorCode.USER_INPUT_INVALID,
                        Messages.get("error.application_core.media.util.model_input_capability_validator.9"));
        } else if (requested != null && optionCount != null && !requested.equals(parseInteger(optionCount))) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.10"));
        }
        if (requested != null && requested <= 0) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.9"));
        }
        if (requested != null
                && requested > 1
                && request.getOptions() != null
                && Boolean.TRUE.equals(request.getOptions().get("force_single"))) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.10"));
        }
        int normalized = ImageBillingCapabilityHelper.normalizeExpectedCount(
                modelConfig.getModelCode(), requested, modelConfig.getMaxOutputCount());
        if (requested != null && requested > normalized) {
            log.warn(Messages.get(
                    "log.application_core.media.util.model_input_capability_validator.1",
                    modelConfig.getModelCode(),
                    normalized,
                    requested));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.11"));
        }
        request.setExpectedImageCount(normalized);
        if (request.getOptions() != null && request.getOptions().containsKey("n")) {
            Map<String, Object> options = new java.util.LinkedHashMap<>(request.getOptions());
            options.put("n", normalized);
            request.setOptions(options);
        }
    }

    private static void validateTextCapability(AiModelConfigVo modelConfig, boolean textPresent) {
        if (textPresent && Boolean.FALSE.equals(modelConfig.getSupportsTextInput())) {
            reject(
                    modelConfig,
                    "parameter",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.12"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.13"));
        }
    }

    private static void validateImageSizeCapability(
            AiModelConfigVo modelConfig, MediaImageGenerateRequest request, JsonNode capability) {
        if (!Boolean.FALSE.equals(modelConfig.getSupportsSizePreset())) {
            return;
        }
        Map<String, Object> options = request.getOptions();
        String optionSize = firstText(options, "resolution", "imageSize", "image_size");
        String size = request.getSize();
        boolean customDimensions = StrUtil.isNotBlank(size)
                && size.trim().matches("(?i)^\\d{1,5}\\s*[*x×]\\s*\\d{1,5}$")
                && capability != null
                && capability.path("allowCustomWH").asBoolean(false);
        boolean upscaleDimensions = customDimensions
                && "image_upscale".equals(normalizeMode(modelConfig.getGenerateMode()))
                && size.trim().equals(optionSize);
        if (StrUtil.isNotBlank(optionSize) && !upscaleDimensions) {
            reject(
                    modelConfig,
                    "parameter",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.14"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.15"));
        }
        if (StrUtil.isNotBlank(size) && !customDimensions) {
            reject(
                    modelConfig,
                    "parameter",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.14"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.15"));
        }
    }

    private static void validateVideoParameterCapabilities(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        validateAutomaticDurationSelection(modelConfig, request);
        boolean lipSync = isLipSyncRequest(modelConfig, request);
        if (!lipSync
                && Boolean.FALSE.equals(modelConfig.getSupportsDuration())
                && request.getDurationSeconds() != null
                && !isVerifiedSourceBillingDuration(modelConfig, request)) {
            reject(
                    modelConfig,
                    "parameter",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.16"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.17"));
        }
        if (lipSync && request.getDurationSeconds() != null) {
            JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
            int duration = request.getDurationSeconds();
            Integer min = configuredInteger(capability, "referenceVideoMinDurationSeconds");
            Integer max = configuredInteger(capability, "referenceVideoMaxDurationSeconds");
            if ((min != null && duration < min) || (max != null && duration > max)) {
                reject(
                        modelConfig,
                        "parameter",
                        Messages.get("error.application_core.media.util.model_input_capability_validator.18"),
                        Messages.get("error.application_core.media.util.model_input_capability_validator.19"));
            }
        }
        if (Boolean.FALSE.equals(modelConfig.getSupportsAspectRatio())
                && !ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig)
                && StrUtil.isNotBlank(request.getAspectRatio())) {
            reject(
                    modelConfig,
                    "parameter",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.20"),
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.2"));
        }
        String size = firstText(request.getOptions(), "resolution", "size", "imageSize", "image_size");
        if (Boolean.FALSE.equals(modelConfig.getSupportsSizePreset())
                && StrUtil.isNotBlank(size)
                && !isVerifiedSourceProcessingResolution(modelConfig, request, size)) {
            reject(
                    modelConfig,
                    "parameter",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.14"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.15"));
        }
    }

    static void validateAutomaticDurationSelection(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        boolean supportsAutomatic = declaresAutomaticDuration(modelConfig.getResolvedDefinition());
        validateDurationValue(modelConfig, request.getDurationSeconds(), supportsAutomatic);
        Map<String, Object> options = request.getOptions();
        if (options == null) return;
        for (String key : List.of("duration", "durationSeconds")) {
            validateDurationValue(modelConfig, options.get(key), supportsAutomatic);
        }
    }

    private static void validateDurationValue(AiModelConfigVo modelConfig, Object raw, boolean supportsAutomatic) {
        if (raw == null) return;
        BigDecimal value;
        try {
            value = new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException ignored) {
            return;
        }
        if (value.signum() >= 0) return;
        if (supportsAutomatic && value.compareTo(BigDecimal.ONE.negate()) == 0) return;
        reject(
                modelConfig,
                "parameter",
                Messages.get("error.application_core.media.util.model_input_capability_validator.33"),
                Messages.get("error.application_core.media.util.model_input_capability_validator.34"));
    }

    private static boolean declaresAutomaticDuration(ModelCapabilityDefinition definition) {
        if (definition == null || definition.getParameters() == null) return false;
        for (ModelParameter parameter : definition.getParameters()) {
            if (!"duration".equals(parameter.getName()) && !"durationSeconds".equals(parameter.getName())) continue;
            if (parameter.getChoices() == null) continue;
            for (Object choice : parameter.getChoices()) {
                if (choice == null) continue;
                try {
                    if (new BigDecimal(String.valueOf(choice)).compareTo(BigDecimal.ONE.negate()) == 0) {
                        return true;
                    }
                } catch (NumberFormatException ignored) {
                    continue;
                }
            }
        }
        return false;
    }

    private static boolean isVerifiedSourceProcessingResolution(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, String resolution) {
        if (!"tencent-mps:subtitle-erase".equals(modelConfig.getProtocol())
                || request.getResolvedReferenceVideos() == null
                || request.getResolvedReferenceVideos().size() != 1) return false;
        var source = request.getResolvedReferenceVideos().get(0);
        if (source.getWidth() == null || source.getHeight() == null) return false;
        int shortSide = Math.min(source.getWidth(), source.getHeight());
        if (shortSide < 1 || shortSide > 2160) return false;
        String derived = shortSide <= 720 ? "720p" : shortSide <= 1080 ? "1080p" : shortSide <= 1440 ? "2K" : "4K";
        return derived.equalsIgnoreCase(resolution);
    }

    private static boolean isVerifiedSourceBillingDuration(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        String protocol = modelConfig.getProtocol();
        boolean depth = "wavespeed:depth-anything-video".equals(protocol);
        boolean subtitle = "tencent-mps:subtitle-erase".equals(protocol);
        if ((!depth && !subtitle)
                || request.getResolvedReferenceVideos() == null
                || request.getResolvedReferenceVideos().size() != 1) return false;
        var source = request.getResolvedReferenceVideos().get(0);
        long maximumMs = subtitle ? 300_000L : 600_000L;
        if (source.getDurationMs() == null || source.getDurationMs() < 1_000L || source.getDurationMs() > maximumMs)
            return false;
        long sourceSeconds = (source.getDurationMs() + 999L) / 1000L;
        long billedSeconds = depth ? Math.max(3L, sourceSeconds) : sourceSeconds;
        return request.getDurationSeconds().longValue() == billedSeconds;
    }

    private static void validateRule(AiModelConfigVo modelConfig, InputState inputs, JsonNode rule, String source) {
        if (rule == null || !rule.isObject()) {
            return;
        }
        validateMaximum(modelConfig, rule, "maxReferenceImages", inputs.imageCount(), "参考图片数量超限");
        validateMinimum(rule, "minReferenceImages", inputs.imageCount(), "至少传%d张图片");
        validateMinimum(rule, "minReferenceVideos", inputs.videoCount(), "至少传%d个视频");
        validateMinimum(rule, "minReferenceAudios", inputs.audioCount(), "至少传%d个音频");
        validateMaximum(modelConfig, rule, "maxReferenceVideos", inputs.videoCount(), "参考视频数量超限");
        validateMaximum(modelConfig, rule, "maxReferenceAudios", inputs.audioCount(), "参考音频数量超限");
        validateMaximum(
                modelConfig,
                rule,
                "maxReferenceMaterials",
                inputs.imageCount() + inputs.videoCount() + inputs.audioCount(),
                "参考素材数量超限");
        if ((rule.has("enabled") && !rule.path("enabled").asBoolean(true))
                || (rule.has("supported") && !rule.path("supported").asBoolean(true))) {
            reject(
                    modelConfig,
                    source,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.21"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.22"));
        }
        validateInputRequirement(modelConfig, inputs, rule, source);
        Set<String> allowed = readInputNames(rule.get(KEY_ALLOWED_INPUTS));
        if (!allowed.isEmpty() && inputs.actualTypes().stream().anyMatch(type -> !isAllowed(type, allowed))) {
            reject(
                    modelConfig,
                    source,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.23"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.22"));
        }
        for (String required : readInputNames(rule.get(KEY_REQUIRED_INPUTS))) {
            if (!inputs.has(required)) {
                reject(
                        modelConfig,
                        source,
                        Messages.get("error.application_core.media.util.model_input_capability_validator.24", required),
                        missingMessage(required));
            }
        }
        validateRequiredAnyOf(modelConfig, inputs, rule.get(KEY_REQUIRED_ANY_OF), source);
    }

    private static void validateScene(AiModelConfigVo modelConfig, JsonNode capability, String scene) {
        Set<String> allowedScenes = readTextValues(capability.get(KEY_ALLOWED_SCENES));
        if (!allowedScenes.isEmpty() && allowedScenes.stream().noneMatch(value -> sameScene(value, scene))) {
            reject(
                    modelConfig,
                    "scene",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.25"),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.22"));
        }
        JsonNode sceneRules = capability.path("sceneRules");
        if (capability.path("strictSceneRules").asBoolean(false) && sceneRules.isObject() && !sceneRules.has(scene)) {
            reject(
                    modelConfig,
                    "scene",
                    Messages.get("error.application_core.media.util.model_input_capability_validator.26", scene),
                    Messages.get("error.application_core.media.util.model_input_capability_validator.22"));
        }
    }

    private static void validateRequiredAnyOf(
            AiModelConfigVo modelConfig, InputState inputs, JsonNode node, String source) {
        if (node == null || !node.isArray() || node.isEmpty()) {
            return;
        }
        boolean nestedGroups = false;
        for (JsonNode item : node) {
            if (item.isArray()) {
                nestedGroups = true;
                Set<String> group = readInputNames(item);
                if (!group.isEmpty() && group.stream().noneMatch(inputs::has)) {
                    reject(
                            modelConfig,
                            source,
                            Messages.get("error.application_core.media.util.model_input_capability_validator.27"),
                            Messages.get("error.application_core.media.util.model_input_capability_validator.28"));
                }
            }
        }
        if (!nestedGroups) {
            Set<String> group = readInputNames(node);
            if (!group.isEmpty() && group.stream().noneMatch(inputs::has)) {
                reject(
                        modelConfig,
                        source,
                        Messages.get("error.application_core.media.util.model_input_capability_validator.29"),
                        Messages.get("error.application_core.media.util.model_input_capability_validator.28"));
            }
        }
    }

    private static void validateMinimum(JsonNode capability, String key, int actual, String template) {
        JsonNode node = capability.get(key);
        if (node != null && node.isNumber() && node.intValue() > 0 && actual < node.intValue()) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID, String.format(template, node.intValue()));
        }
    }

    private static void validateMaximum(AiModelConfigVo model, JsonNode rule, String key, int actual, String message) {
        Integer max = configuredInteger(rule, key);
        if (max != null && max >= 0 && actual > max) {
            reject(model, "count", key + ":" + actual + ">" + max, message);
        }
    }

    private static String resolveImageScene(
            AiModelConfigVo modelConfig, MediaImageGenerateRequest request, InputState inputs) {
        Map<String, Object> options = request.getOptions();
        if (options != null && Boolean.parseBoolean(String.valueOf(options.get("enable_sequential")))) {
            return "sequentialImage";
        }
        String mode = normalizeMode(modelConfig.getGenerateMode());
        boolean hasImage = inputs.has("image");
        if (!hasImage
                && declaresScene(
                        ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson()), "textToImage")) {
            return "textToImage";
        }
        if ("image_edit".equals(mode)) return "imageEdit";
        if ("image_upscale".equals(mode)) return "imageUpscale";
        if ("image_to_image".equals(mode)) return "imageToImage";
        return inputs.has("image") ? "imageToImage" : "textToImage";
    }

    private static void validateInputRequirement(
            AiModelConfigVo modelConfig, InputState inputs, JsonNode rule, String source) {
        String requirement = normalizeMode(ModelCapabilityResolver.readText(rule, "inputRequirement"));
        switch (requirement) {
            case "text_only" -> {
                if (inputs.has("image") || inputs.has("video") || inputs.has("audio")) {
                    reject(
                            modelConfig,
                            source,
                            Messages.get("error.application_core.media.util.model_input_capability_validator.30"),
                            Messages.get("error.application_core.media.util.model_input_capability_validator.22"));
                }
            }
            case "image_required" -> requireInput(modelConfig, inputs, "image", source);
            case "video_required" -> requireInput(modelConfig, inputs, "video", source);
            default -> {}
        }
    }

    private static void validateDefaultInputRequirement(
            AiModelConfigVo modelConfig, InputState inputs, JsonNode capability, JsonNode sceneRule, String scene) {
        if (hasExplicitInputRequirement(capability) || hasExplicitInputRequirement(sceneRule)) {
            return;
        }
        if ("lip_sync".equals(normalizeMode(modelConfig == null ? null : modelConfig.getGenerateMode()))) {
            requireInput(modelConfig, inputs, "video", "generateMode");
            if (!inputs.has("audio") && !inputs.has("text")) {
                reject(
                        modelConfig,
                        "generateMode",
                        Messages.get("error.application_core.media.util.model_input_capability_validator.31"),
                        Messages.get("error.application_core.media.util.model_input_capability_validator.28"));
            }
            return;
        }
        switch (scene) {
            case "imageToImage", "imageEdit", "imageUpscale", "imageToVideo" ->
                requireInput(modelConfig, inputs, "image", "generateMode");
            case "startEndToVideo" -> {
                requireInput(modelConfig, inputs, "firstFrame", "generateMode");
                requireInput(modelConfig, inputs, "lastFrame", "generateMode");
            }
            case "videoToVideo" -> requireInput(modelConfig, inputs, "video", "generateMode");
            case "referenceToVideo" -> {
                if (!inputs.has("image") && !inputs.has("video") && !inputs.has("audio")) {
                    reject(
                            modelConfig,
                            "generateMode",
                            Messages.get("error.application_core.media.util.model_input_capability_validator.32"),
                            Messages.get("error.application_core.media.util.model_input_capability_validator.28"));
                }
            }
            default -> {}
        }
    }

    private static boolean hasExplicitInputRequirement(JsonNode rule) {
        return rule != null
                && rule.isObject()
                && (rule.has(KEY_REQUIRED_INPUTS) || rule.has(KEY_REQUIRED_ANY_OF) || rule.has("inputRequirement"));
    }

    private static void requireInput(AiModelConfigVo modelConfig, InputState inputs, String input, String source) {
        if (!inputs.has(input)) {
            reject(
                    modelConfig,
                    source,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.24", input),
                    missingMessage(input));
        }
    }

    private static boolean declaresScene(JsonNode capability, String scene) {
        if (capability == null || StrUtil.isBlank(scene)) {
            return false;
        }
        if (readTextValues(capability.get(KEY_ALLOWED_SCENES)).stream().anyMatch(value -> sameScene(value, scene))) {
            return true;
        }
        JsonNode sceneRules = capability.path("sceneRules");
        if (!sceneRules.isObject()) {
            return false;
        }
        java.util.Iterator<String> names = sceneRules.fieldNames();
        while (names.hasNext()) {
            if (sameScene(names.next(), scene)) {
                return true;
            }
        }
        return false;
    }

    private static JsonNode capabilityOrMissing(AiModelConfigVo modelConfig) {
        JsonNode capability =
                ModelCapabilityResolver.parseCapability(modelConfig == null ? null : modelConfig.getCapabilityJson());
        return capability == null ? MissingNode.getInstance() : capability;
    }

    private static String scenarioToScene(String raw) {
        if (StrUtil.isBlank(raw)) return null;
        return switch (normalizeMode(raw)) {
            case "text", "text_to_video", "texttovideo" -> "textToVideo";
            case "first_frame", "firstframe", "image_to_video", "imagetovideo" -> "imageToVideo";
            case "first_last_frame", "firstlastframe", "start_end_to_video", "startendtovideo" -> "startEndToVideo";
            case "reference", "reference_to_video", "referencetovideo" -> "referenceToVideo";
            case "edit", "extend", "video_to_video", "videotovideo" -> "videoToVideo";
            case "multi_frame", "multiframe" -> "multiFrame";
            default -> raw.trim();
        };
    }

    private static InputState imageInputs(MediaImageGenerateRequest request) {
        Set<String> images = new LinkedHashSet<>();
        addUrl(images, request.getReferenceImageUrl());
        Map<String, Object> options = request.getOptions();
        addUrls(images, options == null ? null : options.get("referenceImages"));
        addUrls(images, options == null ? null : options.get("images"));
        return new InputState(
                StrUtil.isNotBlank(request.getPrompt()),
                false,
                false,
                images.size(),
                0,
                0,
                images.isEmpty() ? 0 : images.size(),
                0,
                0);
    }

    private static InputState videoInputs(
            AiModelConfigVo modelConfig, JsonNode capability, MediaVideoGenerateRequest request) {
        Map<String, Object> options = request.getOptions();
        Set<String> referenceImages = new LinkedHashSet<>();
        String lastFrame = firstText(options, LAST_FRAME_KEYS);
        boolean hasLastFrame = StrUtil.isNotBlank(lastFrame);
        for (String key : IMAGE_LIST_KEYS) {
            addUrls(referenceImages, options == null ? null : options.get(key));
        }
        Set<String> videos = new LinkedHashSet<>();
        for (String key : VIDEO_SINGLE_KEYS) addUrl(videos, options == null ? null : options.get(key));
        for (String key : VIDEO_LIST_KEYS) addUrls(videos, options == null ? null : options.get(key));
        int audioCount = 0;
        List<ReferenceAudioInput> audios = request.getReferenceAudios();
        if (audios != null) {
            audioCount = (int) audios.stream()
                    .filter(Objects::nonNull)
                    .map(ReferenceAudioInput::getSampleUrl)
                    .filter(StrUtil::isNotBlank)
                    .distinct()
                    .count();
        }
        Object lipSyncAudio = options == null ? null : options.get("audio_url");
        if (lipSyncAudio != null && StrUtil.isNotBlank(String.valueOf(lipSyncAudio))) {
            audioCount = Math.max(audioCount, 1);
        }
        boolean hasOtherReferenceMedia = !referenceImages.isEmpty() || !videos.isEmpty() || audioCount > 0;
        boolean firstFrame = StrUtil.isNotBlank(request.getImageUrl())
                && isFirstFrameSemantic(modelConfig, capability, hasLastFrame)
                && (hasLastFrame || !hasOtherReferenceMedia);
        if (!firstFrame) {
            addUrl(referenceImages, request.getImageUrl());
        }
        int imageCount = referenceImages.size() + (firstFrame ? 1 : 0) + (hasLastFrame ? 1 : 0);
        return new InputState(
                StrUtil.isNotBlank(request.getPrompt()),
                firstFrame,
                hasLastFrame,
                imageCount,
                videos.size(),
                audioCount,
                referenceImages.size(),
                videos.size(),
                audioCount);
    }

    private static boolean hasRawImageInput(MediaImageGenerateRequest request) {
        if (StrUtil.isNotBlank(request.getReferenceImageUrl())) return true;
        Map<String, Object> options = request.getOptions();
        return hasNonBlankValue(options == null ? null : options.get("referenceImages"))
                || hasNonBlankValue(options == null ? null : options.get("images"));
    }

    private static boolean hasRawVideoImageInput(MediaVideoGenerateRequest request) {
        if (StrUtil.isNotBlank(request.getImageUrl())) return true;
        Map<String, Object> options = request.getOptions();
        if (StrUtil.isNotBlank(firstText(options, LAST_FRAME_KEYS))) return true;
        for (String key : IMAGE_LIST_KEYS) {
            if (hasNonBlankValue(options == null ? null : options.get(key))) return true;
        }
        return false;
    }

    private static boolean hasRawVideoInput(Map<String, Object> options, boolean lipSync) {
        if (options == null) return false;
        for (String key : VIDEO_SINGLE_KEYS) {
            if (lipSync && ("videoUrl".equals(key) || "video_url".equals(key))) continue;
            if (hasNonBlankValue(options.get(key))) return true;
        }
        for (String key : VIDEO_LIST_KEYS) {
            if (hasNonBlankValue(options.get(key))) return true;
        }
        return false;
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
        Map<String, Object> options = request == null ? null : request.getOptions();
        return options != null
                && options.containsKey("video_url")
                && (options.containsKey("audio_url") || StrUtil.isNotBlank(request.getPrompt()));
    }

    private static boolean hasNonBlankValue(Object raw) {
        if (raw instanceof List<?> list) return list.stream().anyMatch(ModelInputCapabilityValidator::hasNonBlankValue);
        return raw != null && StrUtil.isNotBlank(String.valueOf(raw));
    }

    private static boolean isFirstFrameSemantic(
            AiModelConfigVo modelConfig, JsonNode capability, boolean hasLastFrame) {
        if (hasLastFrame) return true;
        String imageRole = normalizeMode(ModelCapabilityResolver.readText(capability, "inputImageRole"));
        if (StrUtil.isNotBlank(imageRole)) {
            return "first_frame".equals(imageRole) || "firstframe".equals(imageRole);
        }
        String scenario = normalizeMode(ModelCapabilityResolver.readText(capability, "videoScenario"));
        if (StrUtil.isNotBlank(scenario)) {
            String scene = scenarioToScene(scenario);
            return "imageToVideo".equals(scene) || "startEndToVideo".equals(scene);
        }
        String mode = normalizeMode(modelConfig == null ? null : modelConfig.getGenerateMode());
        return "image_to_video".equals(mode)
                || "first_frame".equals(mode)
                || "first_last_frame".equals(mode)
                || "start_end".equals(mode)
                || "start_end_to_video".equals(mode);
    }

    private static Set<String> readInputNames(JsonNode node) {
        Set<String> values = new LinkedHashSet<>();
        if (node == null) return values;
        if (node.isTextual()) {
            String normalized = normalizeInputName(node.asText());
            if (normalized != null) values.add(normalized);
            return values;
        }
        if (!node.isArray()) return values;
        for (JsonNode item : node) {
            if (item.isTextual()) {
                String normalized = normalizeInputName(item.asText());
                if (normalized != null) values.add(normalized);
            }
        }
        return values;
    }

    private static Set<String> readTextValues(JsonNode node) {
        Set<String> values = new LinkedHashSet<>();
        if (node == null) return values;
        if (node.isTextual() && StrUtil.isNotBlank(node.asText()))
            values.add(node.asText().trim());
        if (node.isArray()) {
            for (JsonNode item : node) {
                if (item.isTextual() && StrUtil.isNotBlank(item.asText()))
                    values.add(item.asText().trim());
            }
        }
        return values;
    }

    private static boolean sameScene(String first, String second) {
        return first != null
                && second != null
                && first.replace("_", "")
                        .replace("-", "")
                        .equalsIgnoreCase(second.replace("_", "").replace("-", ""));
    }

    private static Integer configuredInteger(JsonNode capability, String key) {
        JsonNode node = capability == null ? null : capability.get(key);
        return node != null && node.isNumber() ? node.intValue() : null;
    }

    private static String normalizeInputName(String raw) {
        if (StrUtil.isBlank(raw)) return null;
        String compact = raw.replace("_", "").replace("-", "").trim().toLowerCase(Locale.ROOT);
        return switch (compact) {
            case "text", "prompt" -> "text";
            case "image", "images", "referenceimage", "referenceimages" -> "image";
            case "video", "videos", "referencevideo", "referencevideos" -> "video";
            case "audio", "audios", "referenceaudio", "referenceaudios" -> "audio";
            case "firstframe", "startframe", "startimage" -> "firstFrame";
            case "lastframe", "endframe", "endimage" -> "lastFrame";
            default -> raw.trim();
        };
    }

    private static boolean isAllowed(String actual, Set<String> allowed) {
        if (allowed.contains(actual)) return true;
        return ("firstFrame".equals(actual) || "lastFrame".equals(actual)) && allowed.contains("image");
    }

    private static String missingMessage(String input) {
        return switch (input) {
            case "image" -> "缺少图片输入";
            case "video" -> "缺少视频输入";
            case "audio" -> "缺少音频输入";
            case "firstFrame" -> "缺少首帧";
            case "lastFrame" -> "缺少尾帧";
            default -> "缺少必要输入";
        };
    }

    private static void reject(AiModelConfigVo modelConfig, String source, String reason, String clientMessage) {
        log.info(Messages.get(
                "log.application_core.media.util.model_input_capability_validator.2",
                modelConfig.getModelCode(),
                source,
                reason));
        throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_INVALID, clientMessage);
    }

    private static Integer parseInteger(Object value) {
        try {
            return value == null ? null : Integer.valueOf(String.valueOf(value));
        } catch (NumberFormatException ex) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_INVALID,
                    Messages.get("error.application_core.media.util.model_input_capability_validator.9"));
        }
    }

    private static String firstText(Map<String, Object> options, String... keys) {
        if (options == null) return null;
        for (String key : keys) {
            Object value = options.get(key);
            if (value != null && StrUtil.isNotBlank(String.valueOf(value)))
                return String.valueOf(value).trim();
        }
        return null;
    }

    private static void addUrls(Set<String> target, Object raw) {
        if (raw instanceof List<?> list) list.forEach(item -> addUrl(target, item));
        else addUrl(target, raw);
    }

    private static void addUrl(Set<String> target, Object raw) {
        if (raw == null) return;
        if (raw instanceof Map<?, ?> map) {
            for (String key : new String[] {"key_image", "keyImage", "image_url", "imageUrl", "url"}) {
                if (map.containsKey(key)) {
                    addUrl(target, map.get(key));
                    return;
                }
            }
        }
        String value = String.valueOf(raw).trim();
        if (StrUtil.isNotBlank(value)) target.add(value);
    }

    private static String normalizeMode(String value) {
        return StrUtil.blankToDefault(value, "").trim().toLowerCase(Locale.ROOT);
    }

    private record InputState(
            boolean text,
            boolean firstFrame,
            boolean lastFrame,
            int imageCount,
            int videoCount,
            int audioCount,
            int referenceImageCount,
            int referenceVideoCount,
            int referenceAudioCount) {
        boolean has(String type) {
            return switch (type) {
                case "text" -> text;
                case "image" -> imageCount > 0;
                case "video" -> videoCount > 0;
                case "audio" -> audioCount > 0;
                case "firstFrame" -> firstFrame;
                case "lastFrame" -> lastFrame;
                default -> false;
            };
        }

        Set<String> actualTypes() {
            Set<String> result = new LinkedHashSet<>();
            if (text) result.add("text");
            if (firstFrame) result.add("firstFrame");
            if (lastFrame) result.add("lastFrame");
            if (referenceImageCount > 0) result.add("image");
            if (videoCount > 0) result.add("video");
            if (referenceAudioCount > 0) result.add("audio");
            return result;
        }
    }
}
