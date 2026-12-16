package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_reference_audio")
public class AssetReferenceAudioEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "asset_id", nullable = false)
    private long assetId;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "episode_id")
    private Long episodeId;

    @Column(name = "audio_name", nullable = false, length = 128)
    private String audioName;

    @Column(name = "audio_url", nullable = false, length = 1024)
    private String audioUrl;

    @Column(name = "audio_format", length = 16)
    private String audioFormat;

    @Column(name = "content_type", length = 128)
    private String contentType;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected AssetReferenceAudioEntity() {
    }

    public AssetReferenceAudioEntity(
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
            Instant now) {
        this.ownerUserId = ownerUserId;
        this.assetId = assetId;
        this.projectId = projectId;
        this.episodeId = episodeId;
        this.audioName = audioName;
        this.audioUrl = audioUrl;
        this.audioFormat = audioFormat;
        this.contentType = contentType;
        this.fileSize = fileSize;
        this.durationMs = durationMs;
        this.status = "ACTIVE";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public long getAssetId() {
        return assetId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getEpisodeId() {
        return episodeId;
    }

    public String getAudioName() {
        return audioName;
    }

    public String getAudioUrl() {
        return audioUrl;
    }

    public String getAudioFormat() {
        return audioFormat;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void rename(String audioName, Instant now) {
        this.audioName = audioName;
        this.updatedAt = now;
    }

    public void markDeleted(Instant now) {
        this.deletedAt = now;
        this.updatedAt = now;
        this.status = "DELETED";
    }
}
