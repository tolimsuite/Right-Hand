package com.righthand.asset.service.audio;

import com.righthand.asset.entity.audio.AssetAudioEntity;
import com.righthand.asset.repository.audio.AssetAudioRepository;
import com.righthand.asset.service.AssetPaging;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssetAudioService {
    private final AssetAudioRepository audioRepository;
    private final AssetService assetService;
    private final Clock clock;

    public AssetAudioService(AssetAudioRepository audioRepository, AssetService assetService, Clock clock) {
        this.audioRepository = audioRepository;
        this.assetService = assetService;
        this.clock = clock;
    }

    @Transactional
    public AudioAssetView upload(LocalPrincipal actor, UploadAudioCommand command) {
        if (command == null || command.content() == null || command.content().length == 0) {
            throw new ValidationException("ASSET_UPLOAD_EMPTY", "Uploaded audio content must not be empty.");
        }
        String fileName = command.originalFileName() == null ? null : command.originalFileName().trim();
        String title = AudioAssetSupport.defaultTitle(command.title(), fileName);
        String voiceName = validateOptional(command.voiceName(), 128, "voiceName");
        String emotion = validateOptional(command.emotion(), 32, "emotion");
        Long durationMs = AudioAssetSupport.validateDuration(command.durationMs());
        AssetView asset = assetService.uploadAsset(
                actor,
                new AssetService.UploadAssetCommand(
                        "AUDIO", fileName, command.contentType(), command.content(), null, null, null));
        String format = AudioAssetSupport.formatOf(asset.contentType(), fileName);
        Instant now = clock.instant();
        AssetAudioEntity saved = audioRepository.save(new AssetAudioEntity(
                actor.id(),
                asset.id(),
                command.projectId(),
                command.episodeId(),
                title,
                asset.url(),
                format,
                asset.contentType(),
                asset.sizeBytes(),
                durationMs,
                voiceName,
                emotion,
                now));
        return toView(saved);
    }

    @Transactional(readOnly = true)
    public PageResult<AudioAssetView> list(
            LocalPrincipal actor,
            int page,
            int size,
            Long projectId,
            Long episodeId,
            String keyword,
            String voiceName,
            String emotion) {
        AssetPaging.validate(page, size);
        String search = StringUtils.hasText(keyword) ? keyword.trim() : null;
        String voice = StringUtils.hasText(voiceName) ? voiceName.trim() : null;
        String mood = StringUtils.hasText(emotion) ? emotion.trim() : null;
        Page<AssetAudioEntity> result = audioRepository.search(
                actor.id(), projectId, episodeId, search, voice, mood, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(AssetAudioService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public AudioAssetView get(long audioId, LocalPrincipal actor) {
        AssetAudioEntity entity = require(audioId);
        assertCanAccess(entity, actor);
        return toView(entity);
    }

    @Transactional
    public AudioAssetView rename(long audioId, LocalPrincipal actor, String title) {
        AssetAudioEntity entity = require(audioId);
        assertCanAccess(entity, actor);
        entity.rename(AudioAssetSupport.requireTitle(title), clock.instant());
        return toView(entity);
    }

    @Transactional
    public void delete(long audioId, LocalPrincipal actor) {
        AssetAudioEntity entity = require(audioId);
        assertCanAccess(entity, actor);
        entity.markDeleted(clock.instant());
    }

    private AssetAudioEntity require(long audioId) {
        return audioRepository.findByIdAndDeletedAtIsNull(audioId)
                .orElseThrow(() -> new NotFoundException("AUDIO_ASSET_NOT_FOUND", "Audio asset was not found."));
    }

    private static void assertCanAccess(AssetAudioEntity entity, LocalPrincipal actor) {
        if (!actor.isMgt() && entity.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException("AUDIO_ASSET_ACCESS_DENIED", "You do not have access to this audio asset.");
        }
    }

    private static String validateOptional(String value, int maxLength, String field) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException(
                    "INVALID_AUDIO_FIELD",
                    "Audio " + field + " must not exceed " + maxLength + " characters.");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static AudioAssetView toView(AssetAudioEntity entity) {
        return new AudioAssetView(
                entity.getId(),
                entity.getOwnerUserId(),
                entity.getAssetId(),
                entity.getProjectId(),
                entity.getEpisodeId(),
                entity.getTitle(),
                entity.getAudioUrl(),
                entity.getAudioFormat(),
                entity.getContentType(),
                entity.getSizeBytes(),
                entity.getDurationMs(),
                entity.getVoiceName(),
                entity.getEmotion(),
                entity.getSource(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    public record UploadAudioCommand(
            String title,
            String originalFileName,
            String contentType,
            byte[] content,
            Long projectId,
            Long episodeId,
            Long durationMs,
            String voiceName,
            String emotion) {
    }

    public record AudioAssetView(
            long id,
            long ownerUserId,
            long assetId,
            Long projectId,
            Long episodeId,
            String title,
            String audioUrl,
            String audioFormat,
            String contentType,
            Long sizeBytes,
            Long durationMs,
            String voiceName,
            String emotion,
            String source,
            Instant createdAt,
            Instant updatedAt) {
    }
}
