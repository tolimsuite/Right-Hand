package cn.tolim.righthand.application.core.billing.util;

import cn.hutool.core.text.CharSequenceUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.application.core.media.util.ImageBillingCapabilityHelper;
import cn.tolim.righthand.application.core.media.util.MediaGenerationSceneResolver;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class BillingInputExtractor {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final int TEXT_ESTIMATED_OUTPUT_CHARS_HARD_CAP = 2_000_000;
    private static final int TEXT_ESTIMATED_OUTPUT_TOKENS_HARD_CAP = 1_600_000;
    private static final int IMAGE_EXPECTED_COUNT_HARD_CAP = 16;
    private static final int IMAGE_LAYER_EXPECTED_COUNT_HARD_CAP =
            cn.tolim.righthand.application.core.media.util.Seedream55.MAX_LAYER_IMAGES;
    private static final int VIDEO_DURATION_HARD_CAP_SECONDS = 300;
    private static final int TTS_TEXT_HARD_CAP_CHARS = 50_000;

    private BillingInputExtractor() {}

    public static BillingInput fromImageRequest(MediaImageGenerateRequest request) {
        return fromImageRequest(request, request == null ? null : request.getModelName(), null);
    }

    public static BillingInput fromImageRequest(MediaImageGenerateRequest request, String effectiveModelCode) {
        return fromImageRequest(request, effectiveModelCode, null);
    }

    public static BillingInput fromImageRequest(
            MediaImageGenerateRequest request, String effectiveModelCode, Integer configuredMaxOutputCount) {
        return fromImageRequest(request, effectiveModelCode, configuredMaxOutputCount, null);
    }

    public static BillingInput fromImageRequest(
            MediaImageGenerateRequest request,
            String effectiveModelCode,
            Integer configuredMaxOutputCount,
            AiModelConfigVo modelConfig) {
        Map<String, Object> params = new HashMap<>();
        String resolution = null;
        String effectiveSize = extractFromOptions(request.getOptions(), "size");
        if (CharSequenceUtil.isBlank(effectiveSize)) {
            effectiveSize = request.getSize();
        }
        String upstreamModel = modelConfig == null || CharSequenceUtil.isBlank(modelConfig.getRealModelCode())
                ? effectiveModelCode
                : modelConfig.getRealModelCode();
        if ("gpt-image-2.6-flare".equalsIgnoreCase(upstreamModel)
                || "gpt-image-2.6-sunburst".equalsIgnoreCase(upstreamModel)) {
            effectiveSize =
                    cn.tolim.righthand.application.core.media.provider.impl.OpenAiImageProviderClient.resolveSize(
                            upstreamModel, request);
        }
        if (cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.matches(upstreamModel)) {
            int count = resolveExpectedImageCount(request);
            boolean edit = countReferenceImages(request) > 0;
            Map<String, Object> providerOptions =
                    cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.resolve(
                            request, count, edit);
            effectiveSize = (String) providerOptions.get("size");
            params.put(
                    "miniMaxImagePixels",
                    cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.estimatedOutputPixels(
                            providerOptions));
            Long fixedPixels = cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.deliveredPixels(
                    effectiveSize);
            if (fixedPixels != null) {
                params.put(
                        cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.DELIVERED_IMAGE_PIXELS,
                        fixedPixels);
            }
            params.put("miniMaxPromptEnhanced", !Boolean.TRUE.equals(providerOptions.get("disable_prompt_enhanced")));
        }
        boolean seedream55 = cn.tolim.righthand.application.core.media.util.Seedream55.matches(effectiveModelCode);
        boolean layer = "image_layer_decomposition".equals(request.getCapabilityCode());
        if (seedream55) {
            effectiveSize = layer
                    ? request.getSize()
                    : cn.tolim.righthand.application.core.media.util.Seedream55.generationSize(request);
        }
        if (isGptImageModel(effectiveModelCode)) {
            resolution = ResolutionUtil.parseResolution(effectiveSize);
        } else {
            String explicitResolution = extractFromOptions(request.getOptions(), "resolution");
            if (CharSequenceUtil.isNotBlank(explicitResolution)) {
                String tier = ResolutionUtil.parseTier(explicitResolution);
                resolution = CharSequenceUtil.isNotBlank(tier) ? tier : explicitResolution.trim();
            }
        }
        if (CharSequenceUtil.isBlank(resolution)) {
            resolution = ResolutionUtil.parseTier(effectiveSize);
        }
        if (CharSequenceUtil.isBlank(resolution)) {
            resolution = ResolutionUtil.parseResolution(effectiveSize);
        }
        params.put("resolution", resolution);
        params.put("ratio", ResolutionUtil.parseRatio(request.getSize()));
        String generateMode = resolveGenerateMode(request, effectiveModelCode);
        params.put("generateMode", generateMode);
        int expectedImageCount = seedream55 && layer
                ? cn.tolim.righthand.application.core.media.util.Seedream55.layerCount(request)
                : resolveExpectedImageCount(request);
        expectedImageCount = ImageBillingCapabilityHelper.normalizeExpectedCount(
                effectiveModelCode, expectedImageCount, configuredMaxOutputCount);
        params.put("expectedImageCount", expectedImageCount);
        params.put("imageCount", expectedImageCount);
        int inputChars = request != null && CharSequenceUtil.isNotBlank(request.getPrompt())
                ? request.getPrompt().length()
                : 0;
        params.put("inputChars", inputChars);
        if (request != null && request.getOptions() != null) {
            String imageSize = extractFromOptions(request.getOptions(), "imageSize");
            if (CharSequenceUtil.isBlank(imageSize)) {
                imageSize = extractFromOptions(request.getOptions(), "image_size");
            }
            if (CharSequenceUtil.isNotBlank(imageSize)) {
                params.put("imageSize", imageSize.trim().toUpperCase());
            }
            String aspectRatio = extractFromOptions(request.getOptions(), "aspect_ratio");
            if (CharSequenceUtil.isBlank(aspectRatio)) {
                aspectRatio = extractFromOptions(request.getOptions(), "aspectRatio");
            }
            if (CharSequenceUtil.isNotBlank(aspectRatio)) {
                params.put("aspectRatio", aspectRatio.trim());
            }
            String quality = extractFromOptions(request.getOptions(), "quality");
            if (CharSequenceUtil.isNotBlank(quality)) {
                params.put("quality", quality.trim());
            }
        }
        params.put("referenceImageCount", countReferenceImages(request));
        if (CharSequenceUtil.isNotBlank(effectiveSize)) {
            params.put("rawSize", effectiveSize.trim());
        }
        params.put(
                "outputPixels", seedream55 && layer ? Long.MAX_VALUE : resolveOutputPixels(effectiveSize, modelConfig));
        BillingInput input = new BillingInput("IMAGE", params);
        input.setBudgetContext(request.getBillingBudgetContext());
        return input;
    }

    private static long resolveOutputPixels(String size, AiModelConfigVo modelConfig) {
        if (CharSequenceUtil.isBlank(size)) {
            return Long.MAX_VALUE;
        }
        String normalized = size.trim().replace('×', 'x').replace('*', 'x').toUpperCase();
        if (normalized.matches("\\d{1,5}X\\d{1,5}")) {
            String[] dimensions = normalized.split("X", 2);
            try {
                return Math.multiplyExact(Long.parseLong(dimensions[0]), Long.parseLong(dimensions[1]));
            } catch (NumberFormatException | ArithmeticException ignored) {
                return Long.MAX_VALUE;
            }
        }
        if (modelConfig != null && CharSequenceUtil.isNotBlank(modelConfig.getCapabilityJson())) {
            try {
                JsonNode value = MAPPER.readTree(modelConfig.getCapabilityJson())
                        .path("outputPixelEstimateBySize")
                        .path(normalized);
                if (value.canConvertToLong() && value.longValue() > 0) return value.longValue();
            } catch (Exception ignored) {
            }
        }
        return Long.MAX_VALUE;
    }

    private static boolean isGptImageModel(String modelCode) {
        return CharSequenceUtil.isNotBlank(modelCode) && modelCode.toLowerCase().contains("gpt-image");
    }

    private static int countReferenceImages(MediaImageGenerateRequest request) {
        if (request == null) {
            return 0;
        }
        Set<String> images = new LinkedHashSet<>();
        addMediaUrl(images, request.getReferenceImageUrl());
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            addMediaUrls(images, options.get("images"));
            addMediaUrls(images, options.get("referenceImages"));
        }
        return images.size();
    }

    private static int sizeOfList(Object value) {
        return value instanceof List<?> list ? list.size() : 0;
    }

    private static int resolveExpectedImageCount(MediaImageGenerateRequest request) {
        if (request == null) {
            return 1;
        }
        Map<String, Object> options = request.getOptions();
        int hardCap = "image_layer_decomposition".equals(request.getCapabilityCode())
                ? IMAGE_LAYER_EXPECTED_COUNT_HARD_CAP
                : IMAGE_EXPECTED_COUNT_HARD_CAP;
        if (options != null) {
            Object forceSingle = options.get("force_single");
            if (forceSingle != null && Boolean.parseBoolean(String.valueOf(forceSingle))) {
                return 1;
            }
        }
        Integer explicit = request.getExpectedImageCount();
        if (explicit != null && explicit > 0) {
            if (explicit > hardCap) {
                log.info(
                        Messages.get("log.application_core.billing.util.billing_input_extractor.1", explicit, hardCap));
                throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                        Messages.get("error.application_core.billing.util.billing_input_extractor.1"));
            }
            return explicit;
        }
        if (options != null) {
            Object n = options.get("n");
            if (n != null) {
                int parsed = toInt(n);
                if (parsed > 0) {
                    if (parsed > hardCap) {
                        log.info(Messages.get(
                                "log.application_core.billing.util.billing_input_extractor.1", parsed, hardCap));
                        throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                                Messages.get("error.application_core.billing.util.billing_input_extractor.1"));
                    }
                    return parsed;
                }
            }
        }
        return 1;
    }

    private static String resolveGenerateMode(MediaImageGenerateRequest request, String effectiveModelCode) {
        if (request == null) {
            return "TEXT_TO_IMAGE";
        }
        String modelCode =
                CharSequenceUtil.isNotBlank(effectiveModelCode) ? effectiveModelCode : request.getModelName();
        if (CharSequenceUtil.isNotBlank(modelCode) && "jimeng-image-ultra".equalsIgnoreCase(modelCode)) {
            return "UPSCALE";
        }
        if (CharSequenceUtil.isNotBlank(request.getReferenceImageUrl())) {
            return "IMAGE_EDIT";
        }
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            if (hasNonEmptyList(options.get("images")) || hasNonEmptyList(options.get("referenceImages"))) {
                return "IMAGE_EDIT";
            }
        }
        return "TEXT_TO_IMAGE";
    }

    private static boolean hasNonEmptyList(Object value) {
        return value instanceof List<?> list && !list.isEmpty();
    }

    public static BillingInput fromAudioRequest(MediaAudioGenerateRequest request) {
        if (request != null && request.getVerifiedAudioBillingInput() != null) {
            BillingInput input = new BillingInput("AUDIO", new HashMap<>(request.getVerifiedAudioBillingInput()));
            input.setBudgetContext(request.getBillingBudgetContext());
            return input;
        }
        Map<String, Object> params = new HashMap<>();
        int textLen = request != null && CharSequenceUtil.isNotBlank(request.getTtsText())
                ? request.getTtsText().length()
                : 0;
        if (textLen > TTS_TEXT_HARD_CAP_CHARS) {
            textLen = TTS_TEXT_HARD_CAP_CHARS;
        }
        params.put("textLength", textLen);
        params.put("chars", textLen);
        params.put("ttsChars", textLen);
        if (request != null && CharSequenceUtil.isNotBlank(request.getVoiceCode())) {
            params.put("voiceCode", request.getVoiceCode());
        }
        if (request != null && CharSequenceUtil.isNotBlank(request.getLanguage())) {
            params.put("language", request.getLanguage());
        }
        BillingInput input = new BillingInput("AUDIO", params);
        input.setBudgetContext(request.getBillingBudgetContext());
        return input;
    }

    public static BillingInput fromVideoRequest(MediaVideoGenerateRequest request) {
        return fromVideoRequest(request, null);
    }

    public static BillingInput fromVideoRequest(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        Map<String, Object> params = new HashMap<>();
        params.put(
                "inputChars",
                request.getPrompt() == null ? 0 : request.getPrompt().length());
        if (request.getResolvedReferenceVideos() != null
                && request.getResolvedReferenceVideos().size() == 1) {
            var source = request.getResolvedReferenceVideos().get(0);
            if (source.getWidth() != null && source.getHeight() != null)
                params.put("inputResolution", Math.min(source.getWidth(), source.getHeight()) + "p");
        }
        boolean autoDuration = request.getDurationSeconds() == null || request.getDurationSeconds() == -1;
        int rawDuration = autoDuration
                ? positiveIntOption(
                        request.getOptions(),
                        "billingDurationSeconds",
                        positiveIntOption(request.getOptions(), "duration", 5))
                : request.getDurationSeconds();
        if ("video_enhance".equals(request.getCapabilityCode())
                && request.getResolvedReferenceVideos() != null
                && request.getResolvedReferenceVideos().size() == 1
                && request.getResolvedReferenceVideos().get(0).getDurationMs() != null) {
            rawDuration =
                    Math.toIntExact((request.getResolvedReferenceVideos().get(0).getDurationMs() + 999L) / 1000L);
            autoDuration = false;
        }
        if (rawDuration < 1) {
            rawDuration = 5;
        }
        if (modelConfig != null && "wavespeed:depth-anything-video".equals(modelConfig.getProtocol())) {
            rawDuration = Math.max(3, rawDuration);
        }
        if (modelConfig != null && "topaz:video-express".equals(modelConfig.getProtocol())) {
            params.put("interpolationMode", extractFromOptions(request.getOptions(), "interpolationMode"));
            params.put(
                    "estimatedProviderCredits", extractFromOptions(request.getOptions(), "estimatedProviderCredits"));
        }
        int segments = countMultiFrameSegments(request.getOptions());
        if (segments > 1) {
            rawDuration = rawDuration * segments;
        }
        String protocol = modelConfig == null ? null : modelConfig.getProtocol();
        boolean relayEnhance =
                cn.tolim.righthand.application.core.relay.OfficialRelayVideoClient.PROTOCOL.equals(protocol)
                        && "video_enhance".equals(request.getCapabilityCode())
                        && request.getResolvedReferenceVideos() != null
                        && request.getResolvedReferenceVideos().size() == 1
                        && request.getResolvedReferenceVideos().get(0).getDurationMs() != null;
        int durationCap = "tencent-ci-async-media".equals(protocol) || relayEnhance
                ? Integer.MAX_VALUE
                : "wavespeed:depth-anything-video".equals(protocol) ? 600 : VIDEO_DURATION_HARD_CAP_SECONDS;
        if (rawDuration > durationCap) {
            rawDuration = durationCap;
        }
        params.put("duration", rawDuration);
        params.put("autoDuration", autoDuration);
        String resolution = extractFromOptions(request.getOptions(), "resolution");
        if (CharSequenceUtil.isBlank(resolution)) {
            resolution = extractFromOptions(request.getOptions(), "size");
        }
        if (CharSequenceUtil.isBlank(resolution)
                && modelConfig != null
                && ("topaz:video-express".equals(modelConfig.getProtocol()) || relayEnhance)) {
            resolution = extractFromOptions(request.getOptions(), "targetResolution");
        }
        if (CharSequenceUtil.isNotBlank(resolution)) {
            String tier = ResolutionUtil.parseTier(resolution);
            params.put("resolution", CharSequenceUtil.isNotBlank(tier) ? tier : resolution.trim());
        } else {
            params.put("resolution", ResolutionUtil.inferVideoResolution(request.getAspectRatio()));
        }
        if (CharSequenceUtil.isNotBlank(request.getAspectRatio())) {
            params.put("aspectRatio", request.getAspectRatio().trim());
        }
        Boolean audio = request.getAudio();
        if (audio == null) {
            String optAudio = extractFromOptions(request.getOptions(), "audio");
            if (CharSequenceUtil.isNotBlank(optAudio)) {
                audio = Boolean.parseBoolean(optAudio.trim());
            }
        }
        params.put("audio", Boolean.TRUE.equals(audio));
        String audioMode = extractFromOptions(request.getOptions(), "audioMode");
        if (CharSequenceUtil.isBlank(audioMode)) {
            audioMode = extractFromOptions(request.getOptions(), "audio");
        }
        if (CharSequenceUtil.isBlank(audioMode)) {
            audioMode = Boolean.TRUE.equals(audio) ? "native" : "off";
        } else if ("true".equalsIgnoreCase(audioMode)) {
            audioMode = "native";
        } else if ("false".equalsIgnoreCase(audioMode)) {
            audioMode = "off";
        }
        params.put("audioMode", audioMode.trim().toLowerCase());
        params.put("referenceImageCount", countVideoInputImages(request));
        int inputVideoCount = countInputVideos(request.getOptions());
        params.put("inputVideoCount", inputVideoCount);
        params.put("referenceVideoCount", inputVideoCount);
        params.put("hasVideoInput", inputVideoCount > 0);
        int referenceAudioCount = request.getReferenceAudios() == null
                ? 0
                : (int) request.getReferenceAudios().stream()
                        .filter(java.util.Objects::nonNull)
                        .map(cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput::getSampleUrl)
                        .filter(CharSequenceUtil::isNotBlank)
                        .distinct()
                        .count();
        params.put("referenceAudioCount", referenceAudioCount);
        int inputVideoSeconds = extractInputVideoSeconds(request.getOptions());
        if (isMinimaxH3VideoModel(request.getModelName()) && inputVideoCount > 0) {
            inputVideoSeconds = 0;
        }
        if (request.getResolvedReferenceVideos() != null
                && !request.getResolvedReferenceVideos().isEmpty()) {
            long durationMs = request.getResolvedReferenceVideos().stream()
                    .map(cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput::getDurationMs)
                    .filter(java.util.Objects::nonNull)
                    .reduce(0L, Math::addExact);
            inputVideoSeconds = Math.toIntExact(Math.floorDiv(Math.addExact(durationMs, 999L), 1000L));
        }
        if (request.getMiniMaxRegenerationInputSeconds() != null) {
            inputVideoSeconds = request.getMiniMaxRegenerationInputSeconds();
            params.put("referenceImageCount", request.getMiniMaxRegenerationInputImages());
            params.put("inputVideoCount", inputVideoSeconds > 0 ? 1 : 0);
            params.put("referenceVideoCount", inputVideoSeconds > 0 ? 1 : 0);
            params.put("hasVideoInput", inputVideoSeconds > 0);
        }
        params.put("inputVideoSeconds", inputVideoSeconds);
        String generateMode = null;
        if (modelConfig != null) {
            generateMode = MediaGenerationSceneResolver.resolveVideo(modelConfig, request)
                    .billingGenerateMode();
        }
        if (CharSequenceUtil.isBlank(generateMode)) {
            generateMode = countVideoInputImages(request) > 0 ? "IMAGE_TO_VIDEO" : "TEXT_TO_VIDEO";
            if (isKlingVideoModel(request.getModelName())) {
                generateMode = inputVideoCount > 0 ? "VIDEO_TO_VIDEO" : generateMode;
            } else {
                String requestedMode = extractFromOptions(request.getOptions(), "generateMode");
                if (isLegacyVideoGenerateMode(requestedMode)) {
                    generateMode = requestedMode.trim().toUpperCase();
                }
            }
        }
        params.put("generateMode", generateMode);
        BillingInput input = new BillingInput("VIDEO", params);
        input.setBudgetContext(request.getBillingBudgetContext());
        return input;
    }

    private static boolean isKlingVideoModel(String modelName) {
        return CharSequenceUtil.isNotBlank(modelName)
                && modelName.trim().toLowerCase().startsWith("kling-3.0-");
    }

    private static boolean isMinimaxH3VideoModel(String modelName) {
        return CharSequenceUtil.isNotBlank(modelName)
                && modelName.trim().toLowerCase().startsWith("minimax-h3-");
    }

    private static boolean isLegacyVideoGenerateMode(String mode) {
        return CharSequenceUtil.isNotBlank(mode)
                && ("TEXT_TO_VIDEO".equalsIgnoreCase(mode)
                        || "IMAGE_TO_VIDEO".equalsIgnoreCase(mode)
                        || "EDGE_TO_VIDEO".equalsIgnoreCase(mode)
                        || "MULTI_TO_VIDEO".equalsIgnoreCase(mode));
    }

    private static int countVideoInputImages(MediaVideoGenerateRequest request) {
        if (request == null) {
            return 0;
        }
        int semanticSlots = 0;
        Set<String> semanticUrls = new LinkedHashSet<>();
        if (CharSequenceUtil.isNotBlank(request.getImageUrl())) {
            semanticSlots++;
            addMediaUrl(semanticUrls, request.getImageUrl());
        }
        Set<String> images = new LinkedHashSet<>();
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            for (String key : new String[] {"lastFrameImageUrl", "endImageUrl", "end_image_url"}) {
                Object value = options.get(key);
                if (value != null && CharSequenceUtil.isNotBlank(String.valueOf(value))) {
                    semanticSlots++;
                    addMediaUrl(semanticUrls, value);
                    break;
                }
            }
            addMediaUrls(images, options.get("referenceImages"));
            addMediaUrls(images, options.get("images"));
            for (String key : new String[] {"keyImages", "key_images", "image_settings", "imageSettings"}) {
                if (options.get(key) instanceof List<?> list && !list.isEmpty()) {
                    list.forEach(item -> addMediaUrl(images, item));
                    break;
                }
            }
        }
        images.removeAll(semanticUrls);
        return semanticSlots + images.size();
    }

    private static int countInputVideos(Map<String, Object> options) {
        if (options == null || options.isEmpty()) {
            return 0;
        }
        Set<String> videos = new LinkedHashSet<>();
        for (String key : new String[] {
            "featureVideoUrl", "referenceVideoUrl", "baseVideoUrl", "inputVideoUrl", "videoUrl", "video_url"
        }) {
            Object v = options.get(key);
            if (v != null && CharSequenceUtil.isNotBlank(String.valueOf(v))) {
                addMediaUrl(videos, v);
            }
        }
        addMediaUrls(videos, options.get("referenceVideos"));
        addMediaUrls(videos, options.get("videos"));
        return videos.size();
    }

    private static void addMediaUrls(Set<String> target, Object value) {
        if (value instanceof List<?> list) {
            list.forEach(item -> addMediaUrl(target, item));
        } else {
            addMediaUrl(target, value);
        }
    }

    private static void addMediaUrl(Set<String> target, Object value) {
        if (value instanceof Map<?, ?> map) {
            for (String key : new String[] {"key_image", "keyImage", "image_url", "imageUrl", "url"}) {
                if (map.containsKey(key)) {
                    addMediaUrl(target, map.get(key));
                    return;
                }
            }
            return;
        }
        if (value != null && CharSequenceUtil.isNotBlank(String.valueOf(value))) {
            target.add(String.valueOf(value).trim());
        }
    }

    private static int positiveIntOption(Map<String, Object> options, String key, int fallback) {
        if (options == null || options.get(key) == null) {
            return fallback;
        }
        int value = toInt(options.get(key));
        return value > 0 ? value : fallback;
    }

    private static int extractInputVideoSeconds(Map<String, Object> options) {
        if (options == null || options.isEmpty()) {
            return 0;
        }
        for (String key : new String[] {"inputVideoSeconds", "referenceVideoSeconds", "videoSeconds"}) {
            Object v = options.get(key);
            if (v != null) {
                int parsed = toInt(v);
                if (parsed > 0) {
                    return parsed;
                }
            }
        }
        return 0;
    }

    private static int countMultiFrameSegments(Map<String, Object> options) {
        if (options == null || options.isEmpty()) {
            return 1;
        }
        String[] keys = {"image_settings", "imageSettings", "key_images", "keyImages"};
        for (String key : keys) {
            Object raw = options.get(key);
            if (raw instanceof List<?> list && !list.isEmpty()) {
                return list.size();
            }
        }
        return 1;
    }

    public static BillingInput fromTextRequest(MediaTextGenerateRequest request) {
        return fromTextRequest(request, null);
    }

    public static BillingInput fromTextRequest(MediaTextGenerateRequest request, AiModelConfigVo modelConfig) {
        Map<String, Object> params = new HashMap<>();
        int inputChars = TextTokenEstimator.saturatedCharacterCount(request);
        int conservativeInputTokens = TextTokenEstimator.estimateRequestConservative(request);
        int balancedInputTokens = TextTokenEstimator.estimateRequestBalanced(request);
        int searchLimit =
                cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.isOfficialRoute(modelConfig)
                        ? cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.webSearchLimit(
                                request.getOptions())
                        : 0;
        if (searchLimit > 0) {
            conservativeInputTokens = Math.max(conservativeInputTokens, 128_000);
            balancedInputTokens = Math.max(balancedInputTokens, 128_000);
            params.put("openAiWebSearchLimit", searchLimit);
        }
        if (request.getOpenAiPriorContextTokens() != null) {
            int previous = request.getOpenAiPriorContextTokens();
            conservativeInputTokens = (int) Math.min((long) previous + conservativeInputTokens, Integer.MAX_VALUE);
            balancedInputTokens = (int) Math.min((long) previous + balancedInputTokens, Integer.MAX_VALUE);
        }
        params.put("inputChars", inputChars);
        params.put("inputTokens", conservativeInputTokens);
        params.put("conservativeInputTokens", conservativeInputTokens);
        params.put("balancedInputTokens", balancedInputTokens);

        int estimatedOutputChars = BillingConstants.DEFAULT_ESTIMATED_OUTPUT_CHARS;
        Object requestedOutputChars = extractFromOptionsObj(request.getOptions(), "estimatedOutputChars");
        if (requestedOutputChars != null) {
            estimatedOutputChars =
                    Math.max(0, Math.min(toInt(requestedOutputChars), TEXT_ESTIMATED_OUTPUT_CHARS_HARD_CAP));
        }
        int providerOutputTokens = optionalPositiveTokenLimit(extractFromOptionsObj(
                request.getOptions(),
                cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver.PROVIDER_OUTPUT_TOKENS_KEY));
        int billingOutputTokens = optionalPositiveTokenLimit(extractFromOptionsObj(
                request.getOptions(),
                cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver.BILLING_OUTPUT_TOKENS_KEY));
        if (providerOutputTokens <= 0) {
            providerOutputTokens = optionalPositiveTokenLimit(extractFromOptionsObj(
                    request.getOptions(),
                    cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver
                            .MAX_OUTPUT_TOKENS_KEY));
        }
        if (providerOutputTokens <= 0) {
            providerOutputTokens =
                    cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver.FALLBACK_OUTPUT_TOKENS;
        }
        if (billingOutputTokens <= 0) {
            billingOutputTokens =
                    cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver.billingCeiling(
                            providerOutputTokens);
        }
        int normalizedReasoningBudget = request.getReasoningBudgetTokens() == null
                ? 0
                : positiveTokenBudget(request.getReasoningBudgetTokens());
        boolean reasoningEnabled = Boolean.TRUE.equals(request.getReasoningEnabled());
        params.put("outputTokens", billingOutputTokens);
        params.put("providerOutputTokenCap", providerOutputTokens);
        params.put("billingOutputTokenCeiling", billingOutputTokens);
        params.put("reasoningEnabled", reasoningEnabled);
        params.put("reasoningOverridePresent", request.getReasoningEnabled() != null);
        params.put("reasoningBudgetTokens", normalizedReasoningBudget);
        params.put("reasoningBudgetOverridePresent", normalizedReasoningBudget > 0);
        params.put("outputLimitPresent", true);
        params.put("estimatedOutputChars", estimatedOutputChars);
        params.put("totalChars", (int) Math.min((long) inputChars + estimatedOutputChars, Integer.MAX_VALUE));

        Map<String, Integer> modalityCounts = new HashMap<>();
        if (request.getMessages() != null) {
            for (MediaTextGenerateRequest.TextMessageItem message : request.getMessages()) {
                if (message == null || message.getParts() == null) {
                    continue;
                }
                for (MediaTextGenerateRequest.TextContentPart part : message.getParts()) {
                    if (part != null && part.getType() != null && !"text".equalsIgnoreCase(part.getType())) {
                        modalityCounts.merge(part.getType().trim().toLowerCase(), 1, Integer::sum);
                    }
                }
            }
        }
        Map<String, Object> textOptions = request.getOptions();
        params.put(
                "openAiTier",
                cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.isOfficialRoute(modelConfig)
                        ? cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.quotedTariff(
                                modelConfig, textOptions)
                        : cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.tariff(
                                request.getModelName(), textOptions));
        params.put(
                "openAiCacheTtl",
                cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.cacheTtl(textOptions));
        int legacyImages = textOptions == null
                ? 0
                : sizeOfList(textOptions.get("images")) + sizeOfList(textOptions.get("referenceImages"));
        modalityCounts.merge("image", legacyImages, Integer::sum);
        modalityCounts.forEach((type, count) -> {
            if (count > 0) {
                params.put(type + "InputCount", count);
            }
        });
        BillingInput input = new BillingInput("TEXT", params);
        input.setBudgetContext(request.getBillingBudgetContext());
        return input;
    }

    private static String extractFromOptions(Map<String, Object> options, String key) {
        if (options == null) {
            return null;
        }
        Object val = options.get(key);
        return val != null ? String.valueOf(val) : null;
    }

    private static Object extractFromOptionsObj(Map<String, Object> options, String key) {
        if (options == null) {
            return null;
        }
        return options.get(key);
    }

    private static int toInt(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return BillingConstants.DEFAULT_ESTIMATED_OUTPUT_CHARS;
        }
    }

    private static int optionalPositiveTokenLimit(Object value) {
        if (value == null) {
            return 0;
        }
        long parsed;
        try {
            parsed = value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
        } catch (Exception ignored) {
            return 0;
        }
        return (int) Math.max(0L, Math.min(parsed, TEXT_ESTIMATED_OUTPUT_TOKENS_HARD_CAP));
    }

    private static int positiveTokenBudget(Object value) {
        long parsed;
        try {
            parsed = value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
        } catch (Exception ignored) {
            return 0;
        }
        return (int) Math.max(0L, Math.min(parsed, TEXT_ESTIMATED_OUTPUT_TOKENS_HARD_CAP));
    }

    private static int ceilDiv(int a, int b) {
        if (b <= 0) {
            return a;
        }
        return (a + b - 1) / b;
    }
}
