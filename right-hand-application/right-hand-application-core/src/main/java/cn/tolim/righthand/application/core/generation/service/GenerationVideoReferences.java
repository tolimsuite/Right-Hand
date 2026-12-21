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
import java.util.List;
import java.util.Map;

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
                mediaRequest.setImageUrl(resource.url());
                if ("portrait_combination".equals(mediaRequest.getCapabilityCode())) {
                    mediaRequest.setBackgroundImageResourceId(resource.resourceId());
                }
            } else if ("LAST_FRAME".equals(resource.role())) {
                if (!"IMAGE".equals(resource.mediaType()) || options.containsKey("lastFrameImageUrl")) {
                    throw new ServiceException(
                            Messages.get("error.application_core.generation.service.generation_video_references.3"));
                }
                options.put("lastFrameImageUrl", resource.url());
            }
        }
        List<String> referenceImages = urls(resources, "IMAGE", "REFERENCE");
        List<String> referenceVideos = urls(resources, "VIDEO", "REFERENCE");
        List<Long> referenceVideoResourceIds = resources.stream()
                .filter(resource -> "VIDEO".equals(resource.mediaType()) && "REFERENCE".equals(resource.role()))
                .map(ResolvedResource::resourceId)
                .toList();
        if (!referenceVideoResourceIds.isEmpty()) {
            mediaRequest.setReferenceVideoResourceIds(referenceVideoResourceIds);
        }
        if (CollectionUtil.isNotEmpty(referenceImages)) options.put("referenceImages", referenceImages);
        if (CollectionUtil.isNotEmpty(referenceVideos)) options.put("referenceVideos", referenceVideos);
        List<ReferenceAudioInput> audios = new ArrayList<>();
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
            applyAudioMetadata(audio, resource.metadataJson());
            if (StrUtil.isBlank(audio.getFormat()) || audio.getDurationMs() == null) {
                missingAudioMetadata.add(resource.resourceId().toString());
            }
            audios.add(audio);
        }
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

    private static List<String> urls(List<ResolvedResource> resources, String mediaType, String role) {
        List<String> result = new ArrayList<>();
        for (ResolvedResource resource : resources) {
            if (mediaType.equals(resource.mediaType()) && role.equals(resource.role())) result.add(resource.url());
        }
        return result;
    }
}
