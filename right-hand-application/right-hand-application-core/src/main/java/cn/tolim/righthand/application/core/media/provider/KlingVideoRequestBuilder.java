package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class KlingVideoRequestBuilder {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern IMAGE_TOKEN = Pattern.compile("图片(\\d+)(?:\\[[^\\]]*])?");
    private static final Pattern OFFICIAL_REFERENCE = Pattern.compile("@([A-Za-z][A-Za-z0-9_-]{0,63})");
    private static final Pattern STRAY_AT = Pattern.compile("@(?=\\S)");
    private static final Set<String> RESOLUTIONS = Set.of("720p", "1080p", "4k");
    private static final Set<String> ASPECT_RATIOS = Set.of("16:9", "9:16", "1:1");

    private KlingVideoRequestBuilder() {}

    public static Map<String, Object> buildSubmissionBody(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        return buildSubmissionBody(config, request, false);
    }

    private static Map<String, Object> buildSubmissionBody(
            AiModelConfigVo config, MediaVideoGenerateRequest request, boolean promptPending) {
        int dispatchedImages = validateRequestInputs(config, request);
        MediaVideoGenerateRequest sanitized = new MediaVideoGenerateRequest();
        BeanUtil.copyProperties(request, sanitized);
        sanitized.setPrompt(
                ReferencePromptSanitizer.sanitizePreservingSubjectRefs(request.getPrompt(), dispatchedImages, 0));
        return build(config, sanitized, promptPending);
    }

    public static void validateFullRequest(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        validateFullRequest(config, request, false);
    }

    public static void validateFullRequest(
            AiModelConfigVo config, MediaVideoGenerateRequest request, boolean promptPending) {
        buildSubmissionBody(config, request, promptPending);
    }

    public static Map<String, Object> build(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        return build(config, request, false);
    }

    private static Map<String, Object> build(
            AiModelConfigVo config, MediaVideoGenerateRequest request, boolean promptPending) {
        if (config == null || request == null) {
            return fail(
                    "null model or request",
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.14"));
        }
        String scenario = resolveScenario(config);
        String upstream = ModelCodeResolver.resolveUpstreamModel(config, request.getModelName());
        boolean kling4 = isKling4(upstream);
        ResolvedInputs inputs = resolveAndValidateInputs(config, request, scenario);
        Map<String, Object> options = inputs.options();
        String firstFrame = inputs.firstFrame();
        String lastFrame = inputs.lastFrame();
        reject(
                "kling-4.0-flash".equalsIgnoreCase(upstream) && StrUtil.isNotBlank(lastFrame),
                Messages.get("error.application_core.media.provider.kling_video_request_builder.1"));
        List<String> referenceImages = inputs.referenceImages();
        String featureVideo = inputs.featureVideo();
        String baseVideo = inputs.baseVideo();
        List<ElementInput> elements = inputs.elements();
        List<Map<String, Object>> contents = new ArrayList<>();
        List<String> placeholderImageIds = new ArrayList<>();
        Set<String> allowedReferenceIds = new LinkedHashSet<>();
        int imageIndex = 1;
        if (StrUtil.isNotBlank(firstFrame)) {
            String id = "image_" + imageIndex++;
            contents.add(urlContent("first_frame", firstFrame, isOmni(scenario) ? id : null));
            if (isOmni(scenario)) {
                allowedReferenceIds.add(id);
                if (!KlingConstants.SCENARIO_OMNI_REFERENCE.equals(scenario)) {
                    placeholderImageIds.add(id);
                }
            }
        }
        if (StrUtil.isNotBlank(lastFrame)) {
            String id = "image_" + imageIndex++;
            contents.add(urlContent("last_frame", lastFrame, isOmni(scenario) ? id : null));
            if (isOmni(scenario)) {
                allowedReferenceIds.add(id);
                if (KlingConstants.SCENARIO_OMNI_FIRST_LAST.equals(scenario)) {
                    placeholderImageIds.add(id);
                }
            }
        }
        if (KlingConstants.SCENARIO_OMNI_REFERENCE.equals(scenario)
                || KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario)
                || KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario)) {
            for (String url : referenceImages) {
                String id = "image_" + imageIndex++;
                contents.add(urlContent("refer_image", url, id));
                allowedReferenceIds.add(id);
                placeholderImageIds.add(id);
            }
        }
        if (KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario)) {
            contents.add(urlContent("feature_video", featureVideo, "video_1"));
            allowedReferenceIds.add("video_1");
        }
        if (KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario)) {
            contents.add(urlContent("base_video", baseVideo, "video_1"));
            allowedReferenceIds.add("video_1");
        }
        int elementIndex = 1;
        for (ElementInput element : elements) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", "element");
            item.put("element_id", element.elementId());
            item.put("id", StrUtil.isBlank(element.referenceId()) ? "element_" + elementIndex : element.referenceId());
            if (!allowedReferenceIds.add(String.valueOf(item.get("id")))) {
                fail(
                        "duplicate contents id=" + item.get("id"),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.2"));
            }
            contents.add(item);
            elementIndex++;
        }

        String prompt = rehydratePrompt(StrUtil.trim(request.getPrompt()), placeholderImageIds);
        prompt = retainOnlyDispatchedReferences(prompt, allowedReferenceIds);
        int promptMax = isOmni(scenario) ? 3072 : 2500;
        boolean promptTooLong = kling4 ? exceedsKling4PromptLimit(prompt) : StrUtil.length(prompt) > promptMax;
        if ((!promptPending && StrUtil.isBlank(prompt)) || promptTooLong) {
            fail(
                    "prompt length=" + StrUtil.length(prompt),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.3"));
        }
        if (StrUtil.isNotBlank(prompt)) {
            Map<String, Object> promptContent = new LinkedHashMap<>();
            promptContent.put("type", "prompt");
            promptContent.put("text", prompt);
            contents.add(0, promptContent);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        String suffix = StrUtil.blankToDefault(config.getApiSuffix(), "");
        boolean textEndpoint = kling4 && suffix.startsWith("/text-to-video/");
        boolean imageEndpoint = kling4 && suffix.startsWith("/image-to-video/");
        if (textEndpoint) {
            reject(
                    contents.stream().anyMatch(item -> !"prompt".equals(item.get("type"))),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.4"));
            body.put("prompt", prompt);
        } else {
            body.put("contents", contents);
        }
        Map<String, Object> settings = kling4
                ? buildKling4Settings(upstream, request, options, featureVideo, baseVideo)
                : buildSettings(scenario, request, options, firstFrame, featureVideo, baseVideo);
        if (textEndpoint || imageEndpoint) settings.remove("audio");
        if (imageEndpoint) settings.remove("aspect_ratio");
        if (textEndpoint && "adaptive".equals(settings.get("aspect_ratio"))) settings.put("aspect_ratio", "16:9");
        body.put("settings", settings);
        Map<String, Object> commonOptions = buildCommonOptions(config, options);
        if (!commonOptions.isEmpty()) {
            body.put("options", commonOptions);
        }
        return body;
    }

    private static boolean isKling4(String model) {
        return "kling-4.0".equalsIgnoreCase(model) || "kling-4.0-flash".equalsIgnoreCase(model);
    }

    private static boolean exceedsKling4PromptLimit(String prompt) {
        if (StrUtil.isBlank(prompt)) {
            return false;
        }
        long ascii = prompt.codePoints().filter(codePoint -> codePoint < 128).count();
        long other = prompt.codePointCount(0, prompt.length()) - ascii;
        return ascii * 11_000 + other * 26_000 > 26_000L * 11_000;
    }

    private static Map<String, Object> buildKling4Settings(
            String model, MediaVideoGenerateRequest request, Map<String, Object> options, String feature, String base) {
        boolean flash = "kling-4.0-flash".equalsIgnoreCase(model);
        Map<String, Object> settings = new LinkedHashMap<>();
        String resolution = StrUtil.blankToDefault(
                        firstNonBlank(options, "resolution", "size"), flash ? "720p" : "1080p")
                .toLowerCase(Locale.ROOT);
        reject(
                !"720p".equals(resolution) && (flash || !"1080p".equals(resolution)),
                Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.2"));
        settings.put("resolution", resolution);
        int duration = request.getDurationSeconds() == null
                ? intOption(options, "duration", 10)
                : request.getDurationSeconds();
        reject(
                duration < 3 || duration > (flash ? 20 : 30),
                Messages.get("error.application_core.media.provider.kling_video_request_builder.5"));
        settings.put("duration", duration);
        String audio = options.containsKey("audioMode") || options.containsKey("audio") || request.getAudio() != null
                ? resolveAudio(request, options)
                : "native";
        reject(
                !Set.of("native", "original").contains(audio),
                Messages.get("error.application_core.media.provider.kling_video_request_builder.6"));
        reject(
                "original".equals(audio) && StrUtil.isAllBlank(feature, base),
                Messages.get("error.application_core.media.provider.kling_video_request_builder.7"));
        settings.put("audio", audio);
        String aspect = firstNonBlank(options, "aspect_ratio", "aspectRatio");
        aspect = StrUtil.blankToDefault(aspect, StrUtil.blankToDefault(request.getAspectRatio(), "adaptive"));
        reject(
                !Set.of("21:9", "16:9", "9:16", "1:1", "adaptive").contains(aspect),
                Messages.get("error.application_core.media.provider.kling_video_request_builder.8"));
        settings.put("aspect_ratio", aspect);
        return settings;
    }

    public static int validateRequestInputs(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        if (config == null || request == null) {
            return fail(
                    "null model or request",
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.14"));
        }
        String scenario = resolveScenario(config);
        return resolveAndValidateInputs(config, request, scenario).dispatchedImageCount();
    }

    public static String resolveScenario(AiModelConfigVo config) {
        if (config == null || StrUtil.isBlank(config.getCapabilityJson())) {
            return fail(
                    "missing kling capability",
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.14"));
        }
        try {
            JsonNode root = MAPPER.readTree(config.getCapabilityJson());
            String scenario = root.path("klingScenario").asText("").trim();
            if (!KlingConstants.SCENARIOS.contains(scenario)) {
                return fail(
                        "unknown kling scenario=" + scenario,
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.14"));
            }
            return scenario;
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            return fail(
                    "invalid kling capability json",
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.14"));
        }
    }

    private static ResolvedInputs resolveAndValidateInputs(
            AiModelConfigVo config, MediaVideoGenerateRequest request, String scenario) {
        Map<String, Object> options = request.getOptions() == null ? Map.of() : request.getOptions();
        String firstFrame = StrUtil.trim(request.getImageUrl());
        String lastFrame = firstNonBlank(options, "lastFrameImageUrl", "endImageUrl", "end_image_url");
        List<String> referenceImages = resolveReferenceImages(options);
        String explicitFeatureVideo = firstNonBlank(options, "featureVideoUrl", "referenceVideoUrl");
        String explicitBaseVideo = firstNonBlank(options, "baseVideoUrl", "inputVideoUrl");
        String sharedVideo = firstNonBlank(options, "videoUrl", "video_url");
        List<String> referenceVideos = readStringList(options.get("referenceVideos"));
        if (referenceVideos.isEmpty()) {
            referenceVideos = readStringList(options.get("videos"));
        }
        if (referenceVideos.size() > 1) {
            fail(
                    "multiple reference videos=" + referenceVideos.size(),
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_video_provider_client.2"));
        }
        if (!referenceVideos.isEmpty()) {
            String listVideo = referenceVideos.get(0);
            if ((StrUtil.isNotBlank(explicitFeatureVideo) && !explicitFeatureVideo.equals(listVideo))
                    || (StrUtil.isNotBlank(explicitBaseVideo) && !explicitBaseVideo.equals(listVideo))
                    || (StrUtil.isNotBlank(sharedVideo) && !sharedVideo.equals(listVideo))) {
                fail(
                        "conflicting reference video aliases",
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.9"));
            }
        }
        if (StrUtil.isBlank(sharedVideo) && !referenceVideos.isEmpty()) {
            sharedVideo = referenceVideos.get(0);
        }
        String featureVideo = explicitFeatureVideo;
        String baseVideo = explicitBaseVideo;
        if (KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario) && StrUtil.isBlank(featureVideo)) {
            featureVideo = sharedVideo;
        } else if (KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario) && StrUtil.isBlank(baseVideo)) {
            baseVideo = sharedVideo;
        } else if (!KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario)
                && !KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario)
                && StrUtil.isNotBlank(sharedVideo)) {
            featureVideo = sharedVideo;
        }
        List<ElementInput> elements = readElements(options.get("elements"));
        boolean kling4 = isKling4(StrUtil.blankToDefault(config.getRealModelCode(), config.getModelCode()));
        reject(
                kling4 && !elements.isEmpty(),
                Messages.get("error.application_core.media.provider.kling_video_request_builder.10"));
        validateScenarioInputs(
                scenario, firstFrame, lastFrame, referenceImages, featureVideo, baseVideo, elements, kling4);

        int dispatchedImageCount = countDispatchedImages(scenario, firstFrame, lastFrame, referenceImages);
        int minReferenceImages = ReferenceImageLimiter.readMinFromCapabilityJson(config.getCapabilityJson());
        if (minReferenceImages > 0 && dispatchedImageCount < minReferenceImages) {
            fail(
                    "insufficient dispatched images=" + dispatchedImageCount + "/" + minReferenceImages,
                    Messages.get(
                            "error.application_core.media.provider.kling_video_request_builder.11",
                            minReferenceImages));
        }
        return new ResolvedInputs(
                scenario,
                options,
                firstFrame,
                lastFrame,
                referenceImages,
                featureVideo,
                baseVideo,
                elements,
                dispatchedImageCount);
    }

    private static int countDispatchedImages(
            String scenario, String firstFrame, String lastFrame, List<String> referenceImages) {
        int count = StrUtil.isNotBlank(firstFrame) ? 1 : 0;
        if (StrUtil.isNotBlank(lastFrame)) {
            count++;
        }
        if (KlingConstants.SCENARIO_OMNI_REFERENCE.equals(scenario)
                || KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario)
                || KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario)) {
            count += referenceImages.size();
        }
        return count;
    }

    private static void validateScenarioInputs(
            String scenario,
            String first,
            String last,
            List<String> refs,
            String featureVideo,
            String baseVideo,
            List<ElementInput> elements,
            boolean kling4) {
        boolean hasFirst = StrUtil.isNotBlank(first);
        boolean hasLast = StrUtil.isNotBlank(last);
        boolean hasRefs = !refs.isEmpty();
        boolean hasFeature = StrUtil.isNotBlank(featureVideo);
        boolean hasBase = StrUtil.isNotBlank(baseVideo);
        if (hasLast && !hasFirst) {
            fail(
                    "last frame without first frame",
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.12"));
        }
        switch (scenario) {
            case KlingConstants.SCENARIO_TURBO_I2V,
                    KlingConstants.SCENARIO_STANDARD_I2V,
                    KlingConstants.SCENARIO_OMNI_I2V -> {
                require(hasFirst, Messages.get("error.application_core.media.provider.kling_video_request_builder.13"));
                reject(
                        hasLast || hasRefs || hasFeature || hasBase || !elements.isEmpty(),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.14"));
            }
            case KlingConstants.SCENARIO_STANDARD_MULTI -> {
                require(hasFirst, Messages.get("error.application_core.media.provider.kling_video_request_builder.13"));
                reject(
                        hasRefs || hasFeature || hasBase,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.15"));
                reject(
                        elements.size() > 3,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.16"));
            }
            case KlingConstants.SCENARIO_OMNI_T2V ->
                reject(
                        hasFirst || hasLast || hasRefs || hasFeature || hasBase || !elements.isEmpty(),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.17"));
            case KlingConstants.SCENARIO_OMNI_FIRST_LAST -> {
                require(
                        hasFirst && hasLast,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.18"));
                reject(
                        hasRefs || hasFeature || hasBase,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.19"));
                reject(
                        elements.size() > 3,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.16"));
            }
            case KlingConstants.SCENARIO_OMNI_REFERENCE -> {
                require(
                        hasRefs || !elements.isEmpty(),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.20"));
                reject(
                        hasFeature || hasBase,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.21"));
                reject(
                        hasFirst && elements.size() > 3,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.22"));
                int dispatchedImageCount = refs.size() + (hasFirst ? 1 : 0) + (hasLast ? 1 : 0);
                if (kling4)
                    reject(
                            dispatchedImageCount > 15,
                            Messages.get("error.application_core.media.provider.kling_video_request_builder.23"));
                else validateReferenceCombination(dispatchedImageCount, elements);
            }
            case KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO -> {
                require(
                        hasFeature,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.24"));
                reject(
                        hasFirst || hasLast || hasBase,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.25"));
                if (kling4)
                    reject(
                            refs.size() > 14,
                            Messages.get("error.application_core.media.provider.kling_video_request_builder.26"));
                else validateFeatureVideoCombination(refs.size(), elements);
            }
            case KlingConstants.SCENARIO_OMNI_EDIT -> {
                require(hasBase, Messages.get("error.application_core.media.provider.kling_video_request_builder.27"));
                reject(
                        hasFirst || hasLast || hasFeature,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.28"));
                if (kling4)
                    reject(
                            refs.size() > 14,
                            Messages.get("error.application_core.media.provider.kling_video_request_builder.26"));
                else validateFeatureVideoCombination(refs.size(), elements);
            }
            default ->
                fail(
                        "unknown scenario=" + scenario,
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.14"));
        }
    }

    private static void validateReferenceCombination(int referenceImageCount, List<ElementInput> elements) {
        int videoCharacters = 0;
        int multiImageElements = 0;
        for (ElementInput element : elements) {
            require(
                    StrUtil.isNotBlank(element.elementType()),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.29"));
            if ("video_character_elements".equals(element.elementType())) {
                videoCharacters++;
            } else if ("multi_image_elements".equals(element.elementType())) {
                multiImageElements++;
            } else {
                fail(
                        "unknown elementType=" + element.elementType(),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.30"));
            }
        }
        reject(
                videoCharacters > 3,
                Messages.get("error.application_core.media.provider.kling_video_request_builder.31"));
        if (videoCharacters > 0 && (multiImageElements > 0 || referenceImageCount > 0)) {
            reject(
                    referenceImageCount + multiImageElements > 4,
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.32"));
        } else {
            reject(
                    referenceImageCount + multiImageElements > 7,
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.33"));
        }
    }

    private static void validateFeatureVideoCombination(int referenceImageCount, List<ElementInput> elements) {
        int videoCharacters = 0;
        int multiImageElements = 0;
        for (ElementInput element : elements) {
            require(
                    StrUtil.isNotBlank(element.elementType()),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.29"));
            if ("video_character_elements".equals(element.elementType())) {
                videoCharacters++;
            } else if ("multi_image_elements".equals(element.elementType())) {
                multiImageElements++;
            } else {
                fail(
                        "unknown elementType=" + element.elementType(),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.30"));
            }
        }
        reject(
                videoCharacters > 0 && multiImageElements > 0,
                Messages.get("error.application_core.media.provider.kling_video_request_builder.34"));
        reject(
                videoCharacters > 0 && referenceImageCount > 0,
                Messages.get("error.application_core.media.provider.kling_video_request_builder.35"));
        if (videoCharacters > 0) {
            reject(
                    videoCharacters > 1,
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.36"));
        } else {
            reject(
                    referenceImageCount + multiImageElements > 4,
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.37"));
        }
    }

    private static Map<String, Object> buildSettings(
            String scenario,
            MediaVideoGenerateRequest request,
            Map<String, Object> options,
            String first,
            String featureVideo,
            String baseVideo) {
        Map<String, Object> settings = new LinkedHashMap<>();
        String resolution = StrUtil.blankToDefault(firstNonBlank(options, "resolution", "size"), "720p")
                .toLowerCase(Locale.ROOT);
        if (!RESOLUTIONS.contains(resolution)
                || (KlingConstants.SCENARIO_TURBO_I2V.equals(scenario) && "4k".equals(resolution))) {
            fail(
                    "unsupported resolution=" + resolution,
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.2"));
        }
        settings.put("resolution", resolution);
        int duration =
                request.getDurationSeconds() == null ? intOption(options, "duration", 5) : request.getDurationSeconds();
        if (duration < 3 || duration > 15) {
            fail(
                    "duration out of range=" + duration,
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.5"));
        }
        settings.put("duration", duration);
        if (KlingConstants.SCENARIO_TURBO_I2V.equals(scenario)) {
            reject(
                    hasAny(options, "audioMode", "audio", "multiShot", "multi_shot", "aspect_ratio"),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.38"));
            return settings;
        }

        String audio = resolveAudio(request, options);
        boolean scenarioDefaultMultiShot = KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario)
                || (isOmni(scenario) && !KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario));
        boolean multiShot =
                booleanOption(options, "multiShot", booleanOption(options, "multi_shot", scenarioDefaultMultiShot));
        if (scenario.startsWith("standard_")) {
            if (!Set.of("off", "native").contains(audio)) {
                fail(
                        "standard audio=" + audio,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.39"));
            }
            settings.put("audio", audio);
            settings.put("multi_shot", multiShot);
            reject(
                    hasAny(options, "aspect_ratio", "aspectRatio"),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.40"));
            return settings;
        }

        if (KlingConstants.SCENARIO_OMNI_FEATURE_VIDEO.equals(scenario)) {
            reject(
                    !"off".equals(audio) || !multiShot,
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.41"));
        } else if (KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario)) {
            reject(
                    multiShot || "native".equals(audio),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.42"));
            reject(
                    !Set.of("off", "original").contains(audio),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.43"));
        } else {
            reject(
                    "original".equals(audio),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.44"));
            reject(
                    !Set.of("off", "native").contains(audio),
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.45"));
        }
        settings.put("audio", audio);
        settings.put("multi_shot", multiShot);
        if (KlingConstants.SCENARIO_OMNI_EDIT.equals(scenario)
                && (hasAny(options, "aspect_ratio", "aspectRatio") || StrUtil.isNotBlank(request.getAspectRatio()))) {
            fail(
                    "reference video scenario received aspect ratio",
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.46"));
        }
        String aspect = firstNonBlank(options, "aspect_ratio", "aspectRatio");
        if (StrUtil.isBlank(aspect)) {
            aspect = request.getAspectRatio();
        }
        if (StrUtil.isBlank(first) && StrUtil.isBlank(baseVideo) && StrUtil.isBlank(aspect)) {
            aspect = "16:9";
        }
        if (StrUtil.isNotBlank(aspect)) {
            if (!ASPECT_RATIOS.contains(aspect.trim())) {
                fail(
                        "unsupported aspect=" + aspect,
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.8"));
            }
            settings.put("aspect_ratio", aspect.trim());
        }
        return settings;
    }

    private static Map<String, Object> buildCommonOptions(AiModelConfigVo config, Map<String, Object> options) {
        Map<String, Object> result = new LinkedHashMap<>();
        String callbackUrl = KlingCallbackSupport.resolveCallbackUrlForSubmission(config);
        if (StrUtil.isNotBlank(callbackUrl)) {
            result.put("callback_url", callbackUrl);
        }
        String externalId = firstNonBlank(options, "external_task_id", "externalTaskId");
        if (StrUtil.isNotBlank(externalId)) {
            result.put("external_task_id", externalId);
        }
        boolean watermark = booleanOption(options, "watermark", false);
        Map<String, Object> watermarkInfo = new LinkedHashMap<>();
        watermarkInfo.put("enabled", watermark);
        result.put("watermark_info", watermarkInfo);
        return result;
    }

    private static String resolveAudio(MediaVideoGenerateRequest request, Map<String, Object> options) {
        String explicit = firstNonBlank(options, "audioMode");
        if (StrUtil.isNotBlank(explicit)) {
            return explicit.trim().toLowerCase(Locale.ROOT);
        }
        Object legacy = options.get("audio");
        if (legacy instanceof Boolean bool) {
            return bool ? "native" : "off";
        }
        if (legacy != null && StrUtil.isNotBlank(String.valueOf(legacy))) {
            String value = String.valueOf(legacy).trim().toLowerCase(Locale.ROOT);
            if ("true".equals(value)) {
                return "native";
            }
            if ("false".equals(value)) {
                return "off";
            }
            return value;
        }
        return Boolean.TRUE.equals(request.getAudio()) ? "native" : "off";
    }

    private static String rehydratePrompt(String prompt, List<String> imageIds) {
        if (StrUtil.isBlank(prompt) || imageIds.isEmpty()) {
            return prompt;
        }
        Matcher matcher = IMAGE_TOKEN.matcher(prompt);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            int originalIndex = Integer.parseInt(matcher.group(1));
            String replacement = originalIndex > 0 && originalIndex <= imageIds.size()
                    ? "@" + imageIds.get(originalIndex - 1)
                    : matcher.group();
            matcher.appendReplacement(output, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    private static String retainOnlyDispatchedReferences(String prompt, Set<String> allowedIds) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        Matcher matcher = OFFICIAL_REFERENCE.matcher(prompt);
        StringBuffer protectedText = new StringBuffer();
        while (matcher.find()) {
            String id = matcher.group(1);
            String replacement = allowedIds.contains(id) ? "\u0001" + id : id;
            matcher.appendReplacement(protectedText, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(protectedText);
        String stripped = STRAY_AT.matcher(protectedText.toString()).replaceAll("");
        return stripped.replace('\u0001', '@');
    }

    private static Map<String, Object> urlContent(String type, String url, String id) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", type);
        result.put("url", url);
        if (StrUtil.isNotBlank(id)) {
            result.put("id", id);
        }
        return result;
    }

    private static List<ElementInput> readElements(Object value) {
        List<ElementInput> result = new ArrayList<>();
        if (!(value instanceof Iterable<?> iterable)) {
            return result;
        }
        Set<String> referenceIds = new LinkedHashSet<>();
        for (Object item : iterable) {
            if (item instanceof Map<?, ?> map) {
                String elementId = stringValue(map.get("element_id"));
                if (StrUtil.isBlank(elementId)) {
                    elementId = stringValue(map.get("elementId"));
                }
                require(
                        StrUtil.isNotBlank(elementId),
                        Messages.get("error.application_core.media.provider.kling_video_request_builder.47"));
                String referenceId = stringValue(map.get("id"));
                if (StrUtil.isNotBlank(referenceId) && !referenceIds.add(referenceId)) {
                    fail(
                            "duplicate element id=" + referenceId,
                            Messages.get("error.application_core.media.provider.kling_video_request_builder.2"));
                }
                String elementType = stringValue(map.get("element_type"));
                if (StrUtil.isBlank(elementType)) {
                    elementType = stringValue(map.get("elementType"));
                }
                result.add(new ElementInput(elementId, referenceId, elementType));
            } else if (item != null && StrUtil.isNotBlank(String.valueOf(item))) {
                result.add(new ElementInput(String.valueOf(item).trim(), null, null));
            }
        }
        return result;
    }

    private static List<String> readStringList(Object value) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (value instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                String text = stringValue(item);
                if (StrUtil.isNotBlank(text)) {
                    result.add(text);
                }
            }
        } else if (value instanceof String text && StrUtil.isNotBlank(text)) {
            result.add(text.trim());
        }
        return new ArrayList<>(result);
    }

    public static List<String> resolveReferenceImages(Map<String, Object> options) {
        if (options == null || options.isEmpty()) {
            return List.of();
        }
        List<String> references = readStringList(options.get("referenceImages"));
        return references.isEmpty() ? readStringList(options.get("images")) : references;
    }

    private static boolean isOmni(String scenario) {
        return scenario.startsWith("omni_");
    }

    private static boolean hasAny(Map<String, Object> options, String... keys) {
        for (String key : keys) {
            if (options.containsKey(key) && options.get(key) != null) {
                return true;
            }
        }
        return false;
    }

    private static String firstNonBlank(Map<String, Object> options, String... keys) {
        for (String key : keys) {
            String value = stringValue(options.get(key));
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private static boolean booleanOption(Map<String, Object> options, String key, boolean fallback) {
        Object value = options.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        return value == null ? fallback : Boolean.parseBoolean(String.valueOf(value));
    }

    private static int intOption(Map<String, Object> options, String key, int fallback) {
        Object value = options.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? fallback : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return fail(
                    "duration is not integer",
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.5"));
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            fail(message, message);
        }
    }

    private static void reject(boolean condition, String message) {
        if (condition) {
            fail(message, message);
        }
    }

    private static <T> T fail(String reason, String clientMessage) {
        log.warn("Kling request rejected: {}", reason);
        throw new ServiceException(clientMessage);
    }

    private record ElementInput(String elementId, String referenceId, String elementType) {}

    private record ResolvedInputs(
            String scenario,
            Map<String, Object> options,
            String firstFrame,
            String lastFrame,
            List<String> referenceImages,
            String featureVideo,
            String baseVideo,
            List<ElementInput> elements,
            int dispatchedImageCount) {}
}
