package com.righthand.asset.service.audio;

import com.righthand.asset.entity.audio.AssetReferenceAudioEntity;
import com.righthand.asset.repository.audio.AssetReferenceAudioRepository;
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
public class AssetReferenceAudioService {
    private final AssetReferenceAudioRepository referenceRepository;
    private final AssetService assetService;
    private final Clock clock;

    public AssetReferenceAudioService(
            AssetReferenceAudioRepository referenceRepository, AssetService assetService, Clock clock) {
        this.referenceRepository = referenceRepository;
        this.assetService = assetService;
        this.clock = clock;
    }

    @Transactional
    public ReferenceAudioView upload(LocalPrincipal actor, UploadReferenceAudioCommand command) {
        if (command == null || command.content() == null || command.content().length == 0) {
            throw new ValidationException("ASSET_UPLOAD_EMPTY", "Uploaded reference audio must not be empty.");
        }
        String fileName = command.originalFileName() == null ? null : command.originalFileName().trim();
        String name = AudioAssetSupport.defaultTitle(command.audioName(), fileName);
        name = AudioAssetSupport.requireReferenceName(name);
        Long durationMs = AudioAssetSupport.validateDuration(command.durationMs());
        AssetView asset = assetService.uploadAsset(
                actor,
                new AssetService.UploadAssetCommand(
                        "AUDIO", fileName, command.contentType(), command.content(), null, null, null));
        String format = AudioAssetSupport.formatOf(asset.contentType(), fileName);
        Instant now = clock.instant();
        AssetReferenceAudioEntity saved = referenceRepository.save(new AssetReferenceAudioEntity(
                actor.id(),
                asset.id(),
                command.projectId(),
                command.episodeId(),
                name,
                asset.url(),
                format,
                asset.contentType(),
                asset.sizeBytes(),
                durationMs,
                now));
        return toView(saved);
    }

    @Transactional(readOnly = true)
    public PageResult<ReferenceAudioView> list(
            LocalPrincipal actor,
            int page,
            int size,
            Long projectId,
            Long episodeId,
            String keyword) {
        AssetPaging.validate(page, size);
        String search = StringUtils.hasText(keyword) ? keyword.trim() : null;
        Page<AssetReferenceAudioEntity> result = referenceRepository.search(
                actor.id(), projectId, episodeId, search, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(AssetReferenceAudioService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ReferenceAudioView get(long referenceId, LocalPrincipal actor) {
        AssetReferenceAudioEntity entity = require(referenceId);
        assertCanAccess(entity, actor);
        return toView(entity);
    }

    @Transactional
    public ReferenceAudioView rename(long referenceId, LocalPrincipal actor, String audioName) {
        AssetReferenceAudioEntity entity = require(referenceId);
        assertCanAccess(entity, actor);
        entity.rename(AudioAssetSupport.requireReferenceName(audioName), clock.instant());
        return toView(entity);
    }

    @Transactional
    public void delete(long referenceId, LocalPrincipal actor) {
        AssetReferenceAudioEntity entity = require(referenceId);
        assertCanAccess(entity, actor);
        entity.markDeleted(clock.instant());
    }

    private AssetReferenceAudioEntity require(long referenceId) {
        return referenceRepository.findByIdAndDeletedAtIsNull(referenceId)
                .orElseThrow(() -> new NotFoundException(
                        "REFERENCE_AUDIO_NOT_FOUND", "Reference audio was not found."));
    }

    private static void assertCanAccess(AssetReferenceAudioEntity entity, LocalPrincipal actor) {
        if (!actor.isMgt() && entity.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "REFERENCE_AUDIO_ACCESS_DENIED", "You do not have access to this reference audio.");
        }
    }

    private static ReferenceAudioView toView(AssetReferenceAudioEntity entity) {
        return new ReferenceAudioView(
                entity.getId(),
                entity.getOwnerUserId(),
                entity.getAssetId(),
                entity.getProjectId(),
                entity.getEpisodeId(),
                entity.getAudioName(),
                entity.getAudioUrl(),
                entity.getAudioFormat(),
                entity.getContentType(),
                entity.getFileSize(),
                entity.getDurationMs(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    public record UploadReferenceAudioCommand(
            String audioName,
            String originalFileName,
            String contentType,
            byte[] content,
            Long projectId,
            Long episodeId,
            Long durationMs) {
    }

    public record ReferenceAudioView(
            long id,
            long ownerUserId,
            long assetId,
            Long projectId,
            Long episodeId,
            String audioName,
            String audioUrl,
            String audioFormat,
            String contentType,
            Long fileSize,
            Long durationMs,
            String status,
            Instant createdAt,
            Instant updatedAt) {
    }
}
