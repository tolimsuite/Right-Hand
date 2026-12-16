package com.righthand.studio.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_studio_stage_document")
public class StudioStageDocumentEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "episode_id", nullable = false)
    private long episodeId;

    @Column(nullable = false, length = 32)
    private String stage;

    @Column(name = "content_json", nullable = false, columnDefinition = "TEXT")
    private String contentJson;

    @Column(nullable = false)
    private long revision;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudioStageDocumentEntity() {
    }

    public StudioStageDocumentEntity(long episodeId, String stage, String contentJson, Instant now) {
        this.episodeId = episodeId;
        this.stage = stage;
        this.contentJson = contentJson;
        this.revision = 1;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateContent(String contentJson, Instant now) {
        this.contentJson = contentJson;
        this.revision = this.revision + 1;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getEpisodeId() {
        return episodeId;
    }

    public String getStage() {
        return stage;
    }

    public String getContentJson() {
        return contentJson;
    }

    public long getRevision() {
        return revision;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
