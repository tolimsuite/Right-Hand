package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_audio")
public class AssetAudioEntity {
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

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "audio_url", nullable = false, length = 1024)
    private String audioUrl;

    @Column(name = "audio_format", length = 16)
    private String audioFormat;

    @Column(name = "content_type", length = 128)
    private String contentType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "voice_name", length = 128)
    private String voiceName;

    @Column(length = 32)
    private String emotion;

    @Column(nullable = false, length = 16)
    private String source;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected AssetAudioEntity() {
    }

    public AssetAudioEntity(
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
            Instant now) {
        this.ownerUserId = ownerUserId;
        this.assetId = assetId;
        this.projectId = projectId;
        this.episodeId = episodeId;
        this.title = title;
        this.audioUrl = audioUrl;
        this.audioFormat = audioFormat;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.durationMs = durationMs;
        this.voiceName = voiceName;
        this.emotion = emotion;
        this.source = "UPLOAD";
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

    public String getTitle() {
        return title;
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

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public String getVoiceName() {
        return voiceName;
    }

    public String getEmotion() {
        return emotion;
    }

    public String getSource() {
        return source;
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

    public void rename(String title, Instant now) {
        this.title = title;
        this.updatedAt = now;
    }

    public void markDeleted(Instant now) {
        this.deletedAt = now;
        this.updatedAt = now;
    }
}
