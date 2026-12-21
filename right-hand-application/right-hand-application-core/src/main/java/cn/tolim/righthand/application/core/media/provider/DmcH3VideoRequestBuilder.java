package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DmcH3VideoRequestBuilder {
    public static final String PROTOCOL = "dmc-h3-video";
    private static final Set<String> RATIOS = Set.of("21:9", "16:9", "4:3", "1:1", "3:4", "9:16");
    private static final Set<String> CAPABILITIES = Set.of(
            "text_to_video", "image_to_video", "last_frame_to_video", "start_end_to_video", "reference_to_video");

    private DmcH3VideoRequestBuilder() {}

    public static Map<String, Object> build(
            AiModelConfigVo model, MediaVideoGenerateRequest request, boolean promptPending) {
        if (model == null || request == null || !CAPABILITIES.contains(model.getCapabilityCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.1"));
        if (request.getOptions() != null
                && request.getOptions().keySet().stream()
                        .anyMatch(key -> !Set.of(
                                        "resolution",
                                        "size",
                                        "lastFrameImageUrl",
                                        "endImageUrl",
                                        "end_image_url",
                                        "referenceImages",
                                        "images",
                                        "referenceVideos",
                                        "referenceVideoDurations",
                                        "referenceVideoSeconds",
                                        "inputVideoSeconds",
                                        "sbzVideoGenCtx",
                                        "start_end",
                                        "generate_audio")
                                .contains(key)))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.2"));
        if (Boolean.TRUE.equals(request.getAudio())
                || Boolean.TRUE.equals(
                        request.getOptions() == null
                                ? null
                                : request.getOptions().get("generate_audio")))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.3"));
        String prompt = StrUtil.trimToEmpty(request.getPrompt());
        if (!promptPending && prompt.isBlank())
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.4"));
        if (prompt.codePointCount(0, prompt.length()) > 7000)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.5"));
        Integer duration = request.getDurationSeconds();
        if (duration == null || duration < 1 || duration > 15)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.6"));
        String resolution = option(request, "resolution", "size");
        if (resolution != null && !"768P".equals(resolution))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.7"));

        List<Map<String, Object>> content = new ArrayList<>();
        String first = StrUtil.trimToNull(request.getImageUrl());
        String last = option(request, "lastFrameImageUrl", "endImageUrl", "end_image_url");
        if ("last_frame_to_video".equals(model.getCapabilityCode()) && last == null) {
            last = first;
            first = null;
        }
        List<String> images = urls(request, "referenceImages", "images");
        String frame = "last_frame_to_video".equals(model.getCapabilityCode()) ? last : first;
        if (("image_to_video".equals(model.getCapabilityCode())
                        || "last_frame_to_video".equals(model.getCapabilityCode()))
                && frame != null
                && images.size() == 1
                && frame.equals(images.get(0))) {
            images.clear();
        }
        List<String> videos = new ArrayList<>();
        if (request.getResolvedReferenceVideos() != null)
            for (ReferenceVideoInput input : request.getResolvedReferenceVideos())
                if (input != null && StrUtil.isNotBlank(input.getVideoUrl())) videos.add(input.getVideoUrl());
        List<String> declaredVideos = urls(request, "referenceVideos");
        if (!declaredVideos.isEmpty() && !declaredVideos.equals(videos))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.8"));
        List<ReferenceAudioInput> audios =
                request.getReferenceAudios() == null ? List.of() : request.getReferenceAudios();
        boolean hasReferences = !images.isEmpty()
                || !videos.isEmpty()
                || !audios.isEmpty()
                || request.getReferenceVideoRecordIds() != null
                        && !request.getReferenceVideoRecordIds().isEmpty();
        String ability = model.getCapabilityCode();
        switch (ability) {
            case "text_to_video" -> {
                if (first != null || last != null || hasReferences)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.9"));
            }
            case "image_to_video" -> {
                if (first == null || last != null || hasReferences)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.10"));
                content.add(media("image_url", first, "first_frame"));
            }
            case "last_frame_to_video" -> {
                if (last == null || first != null || hasReferences)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.11"));
                content.add(media("image_url", last, "last_frame"));
            }
            case "start_end_to_video" -> {
                if (first == null || last == null || hasReferences)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.12"));
                content.add(media("image_url", first, "first_frame"));
                content.add(media("image_url", last, "last_frame"));
            }
            case "reference_to_video" -> {
                if (last != null)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.13"));
                if (first != null) images.add(0, first);
                List<String> uniqueImages = new ArrayList<>(new java.util.LinkedHashSet<>(images));
                images.clear();
                images.addAll(uniqueImages);
                if (images.isEmpty()
                        && videos.isEmpty()
                        && audios.isEmpty()
                        && !(request.getReferenceVideoRecordIds() != null
                                && !request.getReferenceVideoRecordIds().isEmpty()))
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.14"));
                if (images.size() > 9
                        || videos.size() > 3
                        || audios.size() > 3
                        || images.size() + videos.size() + audios.size() > 12)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.15"));
                images.forEach(url -> content.add(media("image_url", url, "reference_image")));
                videos.forEach(url -> content.add(media("video_url", url, "reference_video")));
                for (ReferenceAudioInput audio : audios) {
                    if (audio == null || StrUtil.isBlank(audio.getSampleUrl()))
                        throw new ServiceException(
                                Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.16"));
                    content.add(media("audio_url", audio.getSampleUrl(), "reference_audio"));
                }
            }
            default ->
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.1"));
        }
        String ratio = StrUtil.blankToDefault(request.getAspectRatio(), "16:9");
        boolean visual = first != null || last != null || !images.isEmpty() || !videos.isEmpty();
        if (!RATIOS.contains(ratio) && !(visual && "adaptive".equals(ratio)))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.17"));
        String dispatchedPrompt = ReferencePromptSanitizer.sanitizeForAgnes25(
                prompt, "reference_to_video".equals(ability) ? images.size() : 0, videos.size(), audios.size());
        content.add(0, Map.of("type", "text", "text", dispatchedPrompt));
        Map<String, Object> body = new LinkedHashMap<>();
        if (StrUtil.isBlank(model.getRealModelCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.18"));
        body.put("model", model.getRealModelCode());
        body.put("content", content);
        body.put("resolution", "768P");
        body.put("duration", duration);
        body.put("ratio", ratio);
        return body;
    }

    private static Map<String, Object> media(String type, String rawUrl, String role) {
        String url = StrUtil.trimToEmpty(rawUrl);
        if (url.startsWith("/") && !url.startsWith("//"))
            return Map.of("type", type, type, Map.of("url", url), "role", role);
        try {
            URI parsed = URI.create(url);
            if (!"https".equalsIgnoreCase(parsed.getScheme())
                    || parsed.getHost() == null
                    || parsed.getUserInfo() != null
                    || parsed.getFragment() != null) throw new IllegalArgumentException("invalid URL");
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.19"));
        }
        return Map.of("type", type, type, Map.of("url", url), "role", role);
    }

    private static List<String> urls(MediaVideoGenerateRequest request, String... names) {
        List<String> values = new ArrayList<>();
        if (request.getOptions() == null) return values;
        for (String name : names) {
            Object raw = request.getOptions().get(name);
            if (raw instanceof List<?> list)
                for (Object value : list) {
                    if (value instanceof String text) values.add(text);
                    else if (value instanceof Map<?, ?> map && map.get("url") instanceof String text) values.add(text);
                }
        }
        return values;
    }

    private static String option(MediaVideoGenerateRequest request, String... names) {
        if (request.getOptions() == null) return null;
        for (String name : names) {
            Object value = request.getOptions().get(name);
            if (value != null) return String.valueOf(value).trim();
        }
        return null;
    }
}
