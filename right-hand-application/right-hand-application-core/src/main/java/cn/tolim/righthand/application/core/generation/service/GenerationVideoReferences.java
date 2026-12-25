package cn.tolim.righthand.application.core.generation.service;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.generation.service.GenerationResourceResolver.ResolvedResource;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class GenerationVideoReferences {
    private GenerationVideoReferences() {}

    public static void apply(
            MediaVideoGenerateRequest mediaRequest,
            List<ResolvedResource> resources,
            Map<String, Object> options,
            MediaUrlResolver mediaUrlResolver) {
        for (ResolvedResource resource : resources) {
            if ("DOCUMENT".equals(resource.mediaType()))
                throw new ServiceException(
                        Messages.get("error.application_core.generation.service.generation_video_references.1"));
            if ("FIRST_FRAME".equals(resource.role())) {
                if (!"IMAGE".equals(resource.mediaType()) || StrUtil.isNotBlank(mediaRequest.getImageUrl())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.generation.service.generation_video_references.2"));
                }
                mediaRequest.setImageUrl(mediaUrlResolver.toFullUrl(resource.url()));
                if ("portrait_combination".equals(mediaRequest.getCapabilityCode())) {
                    mediaRequest.setBackgroundImageResourceId(resource.resourceId());
                }
            } else if ("LAST_FRAME".equals(resource.role())) {
                if (!"IMAGE".equals(resource.mediaType()) || options.containsKey("lastFrameImageUrl")) {
                    throw new ServiceException(
                            Messages.get("error.application_core.generation.service.generation_video_references.3"));
                }
                options.put("lastFrameImageUrl", mediaUrlResolver.toFullUrl(resource.url()));
            }
        }
        List<String> referenceImages = urls(resources, "IMAGE", "REFERENCE", mediaUrlResolver);
        List<String> referenceVideos = urls(resources, "VIDEO", "REFERENCE", mediaUrlResolver);
        List<Map<String, Object>> imageReferences = namedUrls(resources, "IMAGE", "img_id", null, mediaUrlResolver);
        List<Map<String, Object>> videoReferences = namedUrls(resources, "VIDEO", "video_url", null, mediaUrlResolver);
        List<Long> referenceVideoResourceIds = resources.stream()
                .filter(resource -> "VIDEO".equals(resource.mediaType()) && "REFERENCE".equals(resource.role()))
                .map(ResolvedResource::resourceId)
                .toList();
        if (!referenceVideoResourceIds.isEmpty()) {
            mediaRequest.setReferenceVideoResourceIds(referenceVideoResourceIds);
        }
        if (CollectionUtil.isNotEmpty(referenceImages)) options.put("referenceImages", referenceImages);
        if (CollectionUtil.isNotEmpty(referenceVideos)) options.put("referenceVideos", referenceVideos);
        // These server-built arrays carry the user's canvas mentions as vendor ref_name values.
        // They replace any raw arrays supplied by the client and are only emitted by Heart for
        // models that declare the corresponding protocol field.
        options.remove("image_references");
        options.remove("video_references");
        options.remove("audio_references");
        if (!imageReferences.isEmpty()) options.put("image_references", imageReferences);
        if (!videoReferences.isEmpty()) options.put("video_references", videoReferences);
        resolveSubjects(options, resources, mediaUrlResolver);
        List<ReferenceAudioInput> audios = new ArrayList<>();
        List<Map<String, Object>> audioReferences = new ArrayList<>();
        List<String> missingAudioMetadata = new ArrayList<>();
        int audioIndex = 0;
        for (ResolvedResource resource : resources) {
            if (!"AUDIO".equals(resource.mediaType())) continue;
            if (!"REFERENCE".equals(resource.role()))
                throw new ServiceException(
                        Messages.get("error.application_core.generation.service.generation_video_references.4"));
            ReferenceAudioInput audio = new ReferenceAudioInput();
            audio.setIndex(++audioIndex);
            audio.setName(resource.mention());
            audio.setSourceType(ReferenceAudioInput.SOURCE_UPLOAD);
            audio.setReferenceAudioId(resource.resourceId());
            audio.setSampleUrl(mediaUrlResolver.toFullUrl(resource.url()));
            audio.setFileSize(resource.fileSize());
            applyAudioMetadata(audio, resource.metadataJson());
            if (StrUtil.isBlank(audio.getFormat()) || audio.getDurationMs() == null) {
                missingAudioMetadata.add(resource.resourceId().toString());
            }
            audios.add(audio);
            audioReferences.add(namedReference("audio_url", audio.getSampleUrl(), resource.mention()));
        }
        if (!audioReferences.isEmpty()) options.put("audio_references", audioReferences);
        if (!missingAudioMetadata.isEmpty() && "reference_to_video".equals(mediaRequest.getCapabilityCode())) {
            ApiErrorDetails details = new ApiErrorDetails();
            details.setErrorCode("CANVAS_QUOTE_REFERENCE_AUDIO_METADATA_UNAVAILABLE");
            details.setField("references");
            details.setReason(Messages.get("error.application_core.generation.service.generation_video_references.6"));
            details.setRetryable(true);
            details.setResourceIds(missingAudioMetadata);
            throw new ServiceException(
                            Messages.get("error.application_core.generation.service.generation_video_references.5"),
                            422)
                    .setClientErrorData(details);
        }
        mediaRequest.setReferenceAudios(audios);
        mediaRequest.setOptions(options);
    }

    private static void applyAudioMetadata(ReferenceAudioInput audio, String value) {
        if (StrUtil.isBlank(value)) return;
        try {
            JSONObject metadata = JSON.parseObject(value);
            if (metadata == null) return;
            String format = metadata.getString("format");
            BigDecimal duration = metadata.getBigDecimal("durationSeconds");
            if (format != null
                    && format.matches("[a-z0-9][a-z0-9_-]{0,31}")
                    && duration != null
                    && duration.signum() > 0) {
                audio.setDurationMs(duration.movePointRight(3)
                        .setScale(0, RoundingMode.HALF_UP)
                        .intValueExact());
                audio.setFormat(format);
            }
        } catch (RuntimeException invalidMetadata) {
        }
    }

    private static List<String> urls(
            List<ResolvedResource> resources, String mediaType, String role, MediaUrlResolver mediaUrlResolver) {
        List<String> result = new ArrayList<>();
        for (ResolvedResource resource : resources) {
            if (mediaType.equals(resource.mediaType()) && role.equals(resource.role()))
                result.add(mediaUrlResolver.toFullUrl(resource.url()));
        }
        return result;
    }

    private static List<Map<String, Object>> namedUrls(
            List<ResolvedResource> resources,
            String mediaType,
            String urlKey,
            String role,
            MediaUrlResolver mediaUrlResolver) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ResolvedResource resource : resources) {
            if (!mediaType.equals(resource.mediaType())) continue;
            if (role != null && !role.equals(resource.role())) continue;
            if (role == null && !"REFERENCE".equals(resource.role())) continue;
            result.add(namedReference(urlKey, mediaUrlResolver.toFullUrl(resource.url()), resource.mention()));
        }
        return result;
    }

    private static Map<String, Object> namedReference(String urlKey, String url, String mention) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(urlKey, url);
        if (mention != null && !mention.isBlank()) result.put("ref_name", mention.trim());
        return result;
    }

    private static void resolveSubjects(
            Map<String, Object> options, List<ResolvedResource> resources, MediaUrlResolver mediaUrlResolver) {
        Object raw = options.get("subjects");
        if (raw == null) return;
        if (!(raw instanceof List<?> subjects)) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.generation_video_references.7"));
        }
        List<Map<String, Object>> resolved = new ArrayList<>();
        for (Object entry : subjects) {
            if (!(entry instanceof Map<?, ?> source)) {
                throw new ServiceException(
                        Messages.get("error.application_core.generation.service.generation_video_references.7"));
            }
            for (Object key : source.keySet()) {
                if (!Set.of("name", "images", "videos", "voice_id", "voiceId").contains(String.valueOf(key))) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.generation_video_references.10",
                            String.valueOf(key)));
                }
            }
            String name = StrUtil.trim(Objects.toString(source.get("name"), null));
            if (StrUtil.isBlank(name)) {
                throw new ServiceException(
                        Messages.get("error.application_core.generation.service.generation_video_references.9"));
            }
            List<String> images = resolveSubjectAliases(source.get("images"), "IMAGE", resources, mediaUrlResolver);
            List<String> videos = resolveSubjectAliases(source.get("videos"), "VIDEO", resources, mediaUrlResolver);
            String voiceId = StrUtil.trim(Objects.toString(
                    source.get("voice_id") != null ? source.get("voice_id") : source.get("voiceId"), null));
            if (images.isEmpty() && videos.isEmpty() && StrUtil.isBlank(voiceId)) {
                throw new ServiceException(
                        Messages.get("error.application_core.generation.service.generation_video_references.9"));
            }
            Map<String, Object> subject = new LinkedHashMap<>();
            subject.put("name", name);
            if (!images.isEmpty()) subject.put("images", images);
            if (!videos.isEmpty()) subject.put("videos", videos);
            if (StrUtil.isNotBlank(voiceId)) subject.put("voice_id", voiceId);
            resolved.add(subject);
        }
        if (resolved.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.generation_video_references.9"));
        }
        options.put("subjects", resolved);
    }

    private static List<String> resolveSubjectAliases(
            Object raw, String mediaType, List<ResolvedResource> resources, MediaUrlResolver mediaUrlResolver) {
        if (raw == null) return List.of();
        if (!(raw instanceof List<?> aliases)) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.generation_video_references.7"));
        }
        List<String> result = new ArrayList<>();
        for (Object item : aliases) {
            if (!(item instanceof String text) || StrUtil.isBlank(text)) {
                throw new ServiceException(
                        Messages.get("error.application_core.generation.service.generation_video_references.7"));
            }
            String alias = StrUtil.removePrefix(StrUtil.trim(text), "@");
            ResolvedResource match = resources.stream()
                    .filter(resource -> mediaType.equals(resource.mediaType())
                            && "REFERENCE".equals(resource.role())
                            && alias.equals(resource.mention()))
                    .findFirst()
                    .orElseThrow(() -> new ServiceException(Messages.get(
                            "error.application_core.generation.service.generation_video_references.8", alias)));
            String url = mediaUrlResolver.toFullUrl(match.url());
            if (!result.contains(url)) result.add(url);
        }
        return result;
    }
}
