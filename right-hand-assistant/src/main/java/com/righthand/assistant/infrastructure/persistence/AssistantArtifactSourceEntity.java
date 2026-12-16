package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_artifact_source")
public class AssistantArtifactSourceEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "artifact_id", nullable = false)
    private long artifactId;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(length = 300)
    private String title;

    @Column(nullable = false, length = 1000)
    private String locator;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "coverage_status", nullable = false, length = 24)
    private String coverageStatus;

    @Column(name = "start_offset")
    private Integer startOffset;

    @Column(name = "end_offset")
    private Integer endOffset;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AssistantArtifactSourceEntity() {
    }

    public AssistantArtifactSourceEntity(
            long artifactId,
            long sessionId,
            long ownerUserId,
            String title,
            String locator,
            String content,
            String contentHash,
            String coverageStatus,
            Integer startOffset,
            Integer endOffset,
            Instant now) {
        this.artifactId = artifactId;
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.title = title;
        this.locator = locator;
        this.content = content;
        this.contentHash = contentHash;
        this.coverageStatus = coverageStatus;
        this.startOffset = startOffset;
        this.endOffset = endOffset;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getArtifactId() {
        return artifactId;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getTitle() {
        return title;
    }

    public String getLocator() {
        return locator;
    }

    public String getContent() {
        return content;
    }

    public String getContentHash() {
        return contentHash;
    }

    public String getCoverageStatus() {
        return coverageStatus;
    }

    public Integer getStartOffset() {
        return startOffset;
    }

    public Integer getEndOffset() {
        return endOffset;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
