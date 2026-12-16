package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_artifact")
public class AssistantArtifactEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "run_id")
    private Long runId;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(nullable = false, length = 32)
    private String kind;

    @Column(name = "mime_type", nullable = false, length = 128)
    private String mimeType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "media_json", columnDefinition = "TEXT")
    private String mediaJson;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "review_status", nullable = false, length = 24)
    private String reviewStatus;

    @Column(name = "series_key", length = 128)
    private String seriesKey;

    @Column(name = "episode_index")
    private Integer episodeIndex;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantArtifactEntity() {
    }

    public AssistantArtifactEntity(
            long sessionId,
            long ownerUserId,
            Long runId,
            String title,
            String kind,
            String mimeType,
            String content,
            String mediaJson,
            String contentHash,
            String seriesKey,
            Integer episodeIndex,
            Instant now) {
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.runId = runId;
        this.title = title;
        this.kind = kind;
        this.mimeType = mimeType;
        this.content = content;
        this.mediaJson = mediaJson;
        this.contentHash = contentHash;
        this.reviewStatus = "PENDING";
        this.seriesKey = seriesKey;
        this.episodeIndex = episodeIndex;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markReviewStatus(String newStatus, Instant now) {
        this.reviewStatus = newStatus;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public Long getRunId() {
        return runId;
    }

    public String getTitle() {
        return title;
    }

    public String getKind() {
        return kind;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getContent() {
        return content;
    }

    public String getMediaJson() {
        return mediaJson;
    }

    public String getContentHash() {
        return contentHash;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }

    public String getSeriesKey() {
        return seriesKey;
    }

    public Integer getEpisodeIndex() {
        return episodeIndex;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
