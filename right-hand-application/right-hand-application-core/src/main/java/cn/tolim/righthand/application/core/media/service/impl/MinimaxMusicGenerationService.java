package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MinimaxMusicGenerateRequest;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.application.core.platform.domain.RightHandReferenceAudio;
import cn.tolim.righthand.application.core.platform.mapper.RightHandReferenceAudioMapper;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MinimaxMusicGenerationService {

    private static final Set<String> MODELS = Set.of("music-3.0", "music-2.6", "music-cover");
    private static final long MAX_COVER_BYTES = 50L * 1024 * 1024;
    private final RightHandReferenceAudioMapper referenceAudioMapper;
    private final MediaUrlResolver mediaUrlResolver;
    private final IMediaGenerationService mediaGenerationService;

    public MediaTaskResponse generate(MinimaxMusicGenerateRequest input, Long userId) {
        return mediaGenerationService.generateAudio(prepareRequest(input, userId));
    }

    public Set<String> supportedModels() {
        return MODELS;
    }

    public MediaAudioGenerateRequest prepareRequest(MinimaxMusicGenerateRequest input, Long userId) {
        if (input == null || userId == null || userId <= 0 || !MODELS.contains(input.getModelCode())) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.4"));
        }
        boolean cover = "music-cover".equals(input.getModelCode());
        if (!cover && (input.getReferenceAudioId() != null || StrUtil.isNotBlank(input.getCoverFeatureId()))) {
            throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                    Messages.get("error.application_core.media.service.impl.minimax_music_generation_service.1"));
        }
        if (cover && (input.getReferenceAudioId() == null) == StrUtil.isBlank(input.getCoverFeatureId())) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.media.service.impl.minimax_music_generation_service.2"));
        }
        String prompt = StrUtil.trimToEmpty(input.getPrompt());
        String lyrics = StrUtil.trimToEmpty(input.getLyrics());
        String displayText = prompt.isBlank() ? lyrics : prompt;
        if (displayText.isBlank()) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.media.service.impl.minimax_music_generation_service.3"));
        }
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("prompt", prompt);
        options.put("lyrics", lyrics);
        options.put("isInstrumental", Boolean.TRUE.equals(input.getInstrumental()));
        options.put("lyricsOptimizer", Boolean.TRUE.equals(input.getLyricsOptimizer()));
        if (input.getBitrate() != null) options.put("bitrate", input.getBitrate());
        if (input.getAigcWatermark() != null) options.put("aigcWatermark", input.getAigcWatermark());
        if (StrUtil.isNotBlank(input.getCoverFeatureId())) {
            options.put("coverFeatureId", input.getCoverFeatureId().trim());
        }
        RightHandReferenceAudio reference = null;
        if (input.getReferenceAudioId() != null) {
            reference = referenceAudioMapper.selectOne(new LambdaQueryWrapper<RightHandReferenceAudio>()
                    .eq(RightHandReferenceAudio::getId, input.getReferenceAudioId())
                    .eq(RightHandReferenceAudio::getUserId, userId)
                    .eq(RightHandReferenceAudio::getStatus, "0")
                    .eq(RightHandReferenceAudio::getDelFlag, "0"));
            if (reference == null
                    || reference.getDurationMs() == null
                    || reference.getDurationMs() < 6_000
                    || reference.getDurationMs() > 360_000
                    || reference.getFileSize() == null
                    || reference.getFileSize() > MAX_COVER_BYTES
                    || reference.getFileSize() <= 0
                    || !Set.of("mp3", "wav", "flac")
                            .contains(StrUtil.nullToEmpty(reference.getAudioFormat())
                                    .toLowerCase())) {
                throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                        Messages.get("error.application_core.media.service.impl.minimax_music_generation_service.4"));
            }
            String fullUrl = mediaUrlResolver.toFullUrl(reference.getAudioUrl());
            if (StrUtil.isBlank(fullUrl))
                throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                        Messages.get("error.application_core.media.service.impl.minimax_music_generation_service.4"));
            options.put("audioUrl", fullUrl);
        }
        MediaAudioGenerateRequest request = new MediaAudioGenerateRequest();
        request.setUserId(userId);
        request.setModelName(input.getModelCode());
        request.setCapabilityCode(StrUtil.blankToDefault(StrUtil.trim(input.getCapabilityCode()), "audio"));
        request.setTtsText(displayText);
        request.setAudioFormat(input.getAudioFormat());
        request.setSampleRate(input.getSampleRate());
        request.setOptions(options);
        request.setBizTaskType("minimax_music");
        if (reference != null) request.setProjectId(reference.getProjectId());
        return request;
    }
}
