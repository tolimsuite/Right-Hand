package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.DashscopeConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Wan3VideoRequestBuilder {

    private static final Set<String> RESOLUTIONS = Set.of("480P", "720P", "1080P");
    private static final Set<String> RATIOS = Set.of("ADAPTIVE", "16:9", "4:3", "1:1", "3:4", "9:16");
    private static final Set<String> VIDEO_FORMATS = Set.of("mp4", "mov");
    private static final Set<String> AUDIO_FORMATS = Set.of("wav", "mp3");
    private static final String[] LAST_FRAME_KEYS = {"lastFrameImageUrl", "endImageUrl", "end_image_url"};
    private static final String[] IMAGE_LIST_KEYS = {
        "referenceImages", "images", "keyImages", "key_images", "image_settings", "imageSettings"
    };
    private static final String[] VIDEO_SINGLE_KEYS = {
        "referenceVideoUrl", "featureVideoUrl", "baseVideoUrl", "inputVideoUrl", "videoUrl", "video_url"
    };
    private static final String[] VIDEO_LIST_KEYS = {"referenceVideos", "videos"};

    private Wan3VideoRequestBuilder() {}

    public static boolean supportsModel(AiModelConfigVo modelConfig) {
        if (modelConfig != null && "tokendance".equalsIgnoreCase(modelConfig.getProviderCode())) {
            return false;
        }
        String model = ModelCodeResolver.resolveUpstreamModel(modelConfig, null);
        return supportsModelName(model);
    }

    public static boolean supportsModelName(String modelName) {
        if (StrUtil.isBlank(modelName)) {
            return false;
        }
        String normalized = modelName.trim().toLowerCase(Locale.ROOT);
        return DashscopeConstants.MODEL_WAN3.equals(normalized)
                || DashscopeConstants.MODEL_WAN3_PRIME.equals(normalized);
    }

    public static void validateRawInputs(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (!supportsModel(modelConfig) || request == null) {
            return;
        }
        MediaInputs inputs = collect(request);
        require(
                inputs.imageCount() <= DashscopeConstants.WAN3_MAX_REFERENCE_IMAGES,
                Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.3"));
        require(
                inputs.videos().size() <= DashscopeConstants.WAN3_MAX_REFERENCE_VIDEOS,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.3"));
        require(
                inputs.audios().size() <= DashscopeConstants.WAN3_MAX_REFERENCE_AUDIOS,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.4"));
        validateAudioMetadata(request, inputs.audios());
    }

    public static void validateFullRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        validateFullRequest(modelConfig, request, false);
    }

    public static void validateFullRequest(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, boolean promptPending) {
        if (!supportsModel(modelConfig) || request == null) {
            return;
        }
        MediaInputs inputs = collect(request);
        require(
                inputs.imageCount() <= DashscopeConstants.WAN3_MAX_REFERENCE_IMAGES,
                Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.3"));
        require(
                inputs.videos().size() <= DashscopeConstants.WAN3_MAX_REFERENCE_VIDEOS,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.3"));
        require(
                inputs.audios().size() <= DashscopeConstants.WAN3_MAX_REFERENCE_AUDIOS,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.4"));
        validateAudioMetadata(request, inputs.audios());

        boolean hasLastFrame = StrUtil.isNotBlank(inputs.lastFrame());
        boolean hasReferenceMedia = !inputs.referenceImages().isEmpty()
                || !inputs.videos().isEmpty()
                || !inputs.audios().isEmpty();
        if (hasLastFrame) {
            require(
                    StrUtil.isNotBlank(request.getImageUrl()),
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.5"));
            require(
                    !hasReferenceMedia,
                    Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.7"));
        }
        require(
                promptPending || StrUtil.isNotBlank(request.getPrompt()) || inputs.hasAnyMedia(),
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.6"));

        String resolution = resolution(request);
        require(
                RESOLUTIONS.contains(resolution),
                Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.7"));
        String ratio = ratio(request);
        require(
                RATIOS.contains(ratio.toUpperCase(Locale.ROOT)),
                Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.5"));

        int requestedDuration = request.getDurationSeconds() == null ? 5 : request.getDurationSeconds();
        require(
                requestedDuration == -1
                        || requestedDuration >= DashscopeConstants.WAN3_MIN_OUTPUT_SECONDS
                                && requestedDuration <= DashscopeConstants.WAN3_MAX_OUTPUT_SECONDS,
                Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.4"));

        int inputVideoSeconds = validateInputVideoDurations(request, inputs.videos());
        long inputVideoMs = validatedInputVideoMs(request, inputs.videos(), inputVideoSeconds);
        long availableOutputMs = DashscopeConstants.WAN3_MAX_OUTPUT_SECONDS * 1000L - inputVideoMs;
        if (!inputs.videos().isEmpty() && requestedDuration > 0) {
            require(
                    requestedDuration * 1000L <= availableOutputMs,
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.7"));
        }
        int safeOutputSeconds = requestedDuration == -1
                ? Math.max(DashscopeConstants.WAN3_MIN_OUTPUT_SECONDS, Math.toIntExact(availableOutputMs / 1000L))
                : requestedDuration;
        Map<String, Object> options =
                request.getOptions() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getOptions());
        options.put("billingDurationSeconds", safeOutputSeconds);
        if (inputVideoSeconds > 0) {
            options.put("inputVideoSeconds", inputVideoSeconds);
        }
        request.setOptions(options);
    }

    public static Map<String, Object> buildSubmissionBody(
            String modelName, AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        validateFullRequest(modelConfig, request);
        MediaInputs inputs = collect(request);
        List<Map<String, Object>> media = new ArrayList<>();
        boolean hasLastFrame = StrUtil.isNotBlank(inputs.lastFrame());
        boolean referenceMode = !hasLastFrame
                && (!inputs.referenceImages().isEmpty()
                        || !inputs.videos().isEmpty()
                        || !inputs.audios().isEmpty());
        int referenceImageCount = 0;
        if (hasLastFrame) {
            media.add(media("first_frame", request.getImageUrl()));
            media.add(media("last_frame", inputs.lastFrame()));
        } else if (referenceMode) {
            if (StrUtil.isNotBlank(request.getImageUrl())) {
                media.add(media("reference_image", request.getImageUrl()));
                referenceImageCount++;
            }
            for (String url : inputs.referenceImages()) {
                media.add(media("reference_image", url));
                referenceImageCount++;
            }
            inputs.videos().forEach(url -> media.add(media("reference_video", url)));
            inputs.audios().forEach(audio -> media.add(media("reference_audio", audio.getSampleUrl())));
        } else if (StrUtil.isNotBlank(request.getImageUrl())) {
            media.add(media("first_frame", request.getImageUrl()));
        }

        Map<String, Object> input = new LinkedHashMap<>();
        String prompt = ReferencePromptSanitizer.sanitizeForWan3(
                request.getPrompt(),
                referenceImageCount,
                inputs.videos().size(),
                inputs.audios().size());
        if (StrUtil.isNotBlank(prompt)) {
            input.put("prompt", prompt);
        }
        if (!media.isEmpty()) {
            input.put("media", media);
        }

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("resolution", resolution(request));
        parameters.put("ratio", ratio(request));
        parameters.put("duration", request.getDurationSeconds() == null ? 5 : request.getDurationSeconds());
        parameters.put("audio", request.getAudio() == null || Boolean.TRUE.equals(request.getAudio()));
        copyBooleanOption(request, parameters, "prompt_extend");
        copyBooleanOption(request, parameters, "watermark");
        copyIntegerOption(request, parameters, "seed");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", modelName);
        body.put("input", input);
        body.put("parameters", parameters);
        return body;
    }

    private static int validateInputVideoDurations(MediaVideoGenerateRequest request, List<String> videos) {
        if (videos.isEmpty()) {
            return 0;
        }
        Map<String, Object> options = request.getOptions();
        List<Integer> durations =
                integerList(firstOption(options, "referenceVideoDurations", "videoDurations", "inputVideoDurations"));
        int declaredTotal =
                positiveInteger(firstOption(options, "inputVideoSeconds", "referenceVideoSeconds", "videoSeconds"));
        if (!durations.isEmpty()) {
            require(
                    durations.size() == videos.size(),
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.8"));
            int sum = 0;
            for (Integer seconds : durations) {
                require(
                        seconds != null
                                && seconds >= DashscopeConstants.WAN3_MIN_MEDIA_SECONDS
                                && seconds <= DashscopeConstants.WAN3_MAX_INPUT_VIDEO_SECONDS,
                        Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.2"));
                sum += seconds;
            }
            require(
                    declaredTotal <= 0 || declaredTotal == sum,
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.9"));
            declaredTotal = sum;
        }
        require(
                declaredTotal > 0,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.10"));
        require(
                declaredTotal >= videos.size() && declaredTotal <= DashscopeConstants.WAN3_MAX_INPUT_VIDEO_SECONDS,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.11"));
        return declaredTotal;
    }

    private static long validatedInputVideoMs(
            MediaVideoGenerateRequest request, List<String> videos, int inputVideoSeconds) {
        long fallbackMs = inputVideoSeconds * 1000L;
        if (videos.isEmpty() || request.getResolvedReferenceVideos() == null) {
            return fallbackMs;
        }
        Map<String, Long> known = new HashMap<>();
        for (var reference : request.getResolvedReferenceVideos()) {
            if (reference != null && reference.getDurationMs() != null) {
                known.put(reference.getVideoUrl(), reference.getDurationMs());
            }
        }
        if (!known.keySet().containsAll(videos)) {
            return fallbackMs;
        }
        long maxMs = DashscopeConstants.WAN3_MAX_INPUT_VIDEO_SECONDS * 1000L;
        long totalMs = 0L;
        for (String video : videos) {
            long durationMs = known.get(video);
            require(
                    durationMs >= DashscopeConstants.WAN3_MIN_MEDIA_SECONDS * 1000L && durationMs <= maxMs,
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.2"));
            totalMs += durationMs;
        }
        require(
                totalMs <= maxMs,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.11"));
        return totalMs;
    }

    private static void validateAudioMetadata(MediaVideoGenerateRequest request, List<ReferenceAudioInput> audios) {
        if (audios.isEmpty()) {
            return;
        }
        require(
                !Boolean.FALSE.equals(request.getAudio()),
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.12"));
        long totalDurationMs = 0L;
        for (ReferenceAudioInput audio : audios) {
            String format = StrUtil.blankToDefault(audio.getFormat(), "").trim().toLowerCase(Locale.ROOT);
            require(
                    AUDIO_FORMATS.contains(format),
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.13"));
            Integer durationMs = audio.getDurationMs();
            require(
                    durationMs != null
                            && durationMs >= DashscopeConstants.WAN3_MIN_MEDIA_SECONDS * 1000
                            && durationMs <= DashscopeConstants.WAN3_MAX_INPUT_AUDIO_SECONDS * 1000,
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.14"));
            totalDurationMs += durationMs;
        }
        require(
                totalDurationMs <= DashscopeConstants.WAN3_MAX_INPUT_AUDIO_SECONDS * 1000L,
                Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.14"));
    }

    private static MediaInputs collect(MediaVideoGenerateRequest request) {
        Map<String, Object> options = request.getOptions();
        String lastFrame = firstText(options, LAST_FRAME_KEYS);
        LinkedHashSet<String> referenceImages = new LinkedHashSet<>();
        for (String key : IMAGE_LIST_KEYS) {
            addUrls(referenceImages, options == null ? null : options.get(key));
        }
        LinkedHashSet<String> videos = new LinkedHashSet<>();
        for (String key : VIDEO_SINGLE_KEYS) {
            addUrl(videos, options == null ? null : options.get(key));
        }
        for (String key : VIDEO_LIST_KEYS) {
            addUrls(videos, options == null ? null : options.get(key));
        }
        validateVideoFormats(options, new ArrayList<>(videos));
        LinkedHashMap<String, ReferenceAudioInput> audios = new LinkedHashMap<>();
        if (request.getReferenceAudios() != null) {
            for (ReferenceAudioInput audio : request.getReferenceAudios()) {
                if (audio != null && StrUtil.isNotBlank(audio.getSampleUrl())) {
                    audios.putIfAbsent(audio.getSampleUrl().trim(), audio);
                }
            }
        }
        int semanticImages = StrUtil.isNotBlank(request.getImageUrl()) ? 1 : 0;
        if (StrUtil.isNotBlank(lastFrame)) {
            semanticImages++;
        }
        referenceImages.remove(StrUtil.trim(request.getImageUrl()));
        referenceImages.remove(lastFrame);
        return new MediaInputs(
                lastFrame,
                new ArrayList<>(referenceImages),
                new ArrayList<>(videos),
                new ArrayList<>(audios.values()),
                semanticImages + referenceImages.size());
    }

    private static void validateVideoFormats(Map<String, Object> options, List<String> videos) {
        List<String> declared = stringList(firstOption(options, "referenceVideoFormats", "videoFormats"));
        if (!declared.isEmpty()) {
            require(
                    declared.size() == videos.size(),
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.15"));
            declared.forEach(format -> require(
                    VIDEO_FORMATS.contains(format.toLowerCase(Locale.ROOT)),
                    Messages.get(
                            "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.6")));
            return;
        }
        for (String url : videos) {
            String extension = extension(url);
            if (StrUtil.isNotBlank(extension)) {
                require(
                        VIDEO_FORMATS.contains(extension),
                        Messages.get(
                                "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.6"));
            }
        }
    }

    private static String extension(String rawUrl) {
        try {
            String path = URI.create(rawUrl).getPath();
            int slash = path == null ? -1 : path.lastIndexOf('/');
            int dot = path == null ? -1 : path.lastIndexOf('.');
            if (dot <= slash || dot == path.length() - 1) {
                return null;
            }
            return path.substring(dot + 1).toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String resolution(MediaVideoGenerateRequest request) {
        String value = textOption(request.getOptions(), "resolution", "size");
        return StrUtil.isBlank(value) ? "720P" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String ratio(MediaVideoGenerateRequest request) {
        return StrUtil.isBlank(request.getAspectRatio())
                ? "adaptive"
                : request.getAspectRatio().trim();
    }

    private static Map<String, Object> media(String type, String url) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", type);
        item.put("url", url);
        return item;
    }

    private static void copyBooleanOption(MediaVideoGenerateRequest request, Map<String, Object> target, String key) {
        Object value = optionIncludingParameters(request.getOptions(), key);
        if (value instanceof Boolean bool) {
            target.put(key, bool);
        } else if (value != null
                && ("true".equalsIgnoreCase(String.valueOf(value))
                        || "false".equalsIgnoreCase(String.valueOf(value)))) {
            target.put(key, Boolean.parseBoolean(String.valueOf(value)));
        }
    }

    private static void copyIntegerOption(MediaVideoGenerateRequest request, Map<String, Object> target, String key) {
        Object value = optionIncludingParameters(request.getOptions(), key);
        if (value != null) {
            try {
                target.put(key, Integer.parseInt(String.valueOf(value)));
            } catch (NumberFormatException ignored) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.1"));
            }
        }
    }

    private static Object optionIncludingParameters(Map<String, Object> options, String key) {
        if (options == null) {
            return null;
        }
        if (options.containsKey(key)) {
            return options.get(key);
        }
        Object parameters = options.get("parameters");
        return parameters instanceof Map<?, ?> map ? map.get(key) : null;
    }

    private static Object firstOption(Map<String, Object> options, String... keys) {
        if (options == null) return null;
        for (String key : keys) {
            if (options.get(key) != null) return options.get(key);
        }
        return null;
    }

    private static String firstText(Map<String, Object> options, String... keys) {
        Object value = firstOption(options, keys);
        return value == null ? null : StrUtil.trimToNull(String.valueOf(value));
    }

    private static String textOption(Map<String, Object> options, String... keys) {
        return firstText(options, keys);
    }

    private static List<Integer> integerList(Object value) {
        List<Integer> result = new ArrayList<>();
        if (!(value instanceof List<?> list)) return result;
        for (Object item : list) {
            try {
                result.add(Integer.parseInt(String.valueOf(item)));
            } catch (Exception ignored) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.2"));
            }
        }
        return result;
    }

    private static List<String> stringList(Object value) {
        List<String> result = new ArrayList<>();
        if (!(value instanceof List<?> list)) return result;
        for (Object item : list) {
            if (item != null && StrUtil.isNotBlank(String.valueOf(item))) {
                result.add(String.valueOf(item).trim());
            }
        }
        return result;
    }

    private static int positiveInteger(Object value) {
        if (value == null) return 0;
        try {
            int parsed = Integer.parseInt(String.valueOf(value));
            return parsed > 0 ? parsed : 0;
        } catch (NumberFormatException ignored) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.wan3_video_request_builder.2"));
        }
    }

    private static void addUrls(Set<String> target, Object value) {
        if (value instanceof List<?> list) {
            list.forEach(item -> addUrl(target, item));
        } else {
            addUrl(target, value);
        }
    }

    private static void addUrl(Set<String> target, Object value) {
        if (value instanceof Map<?, ?> map) {
            for (String key : new String[] {"key_image", "keyImage", "image_url", "imageUrl", "url"}) {
                if (map.containsKey(key)) {
                    addUrl(target, map.get(key));
                    return;
                }
            }
            return;
        }
        if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
            target.add(String.valueOf(value).trim());
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new ServiceException(message);
        }
    }

    private record MediaInputs(
            String lastFrame,
            List<String> referenceImages,
            List<String> videos,
            List<ReferenceAudioInput> audios,
            int imageCount) {
        boolean hasAnyMedia() {
            return imageCount > 0 || !videos.isEmpty() || !audios.isEmpty();
        }
    }
}
