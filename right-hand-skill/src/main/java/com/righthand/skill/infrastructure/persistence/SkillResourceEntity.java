package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_resource")
public class SkillResourceEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "skill_version_id", nullable = false)
    private long skillVersionId;

    @Column(nullable = false, length = 512)
    private String path;

    @Column(name = "content_type", nullable = false, length = 128)
    private String contentType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SkillResourceEntity() {
    }

    public SkillResourceEntity(
            long skillVersionId,
            String path,
            String contentType,
            String content,
            String sha256,
            Instant now) {
        this.skillVersionId = skillVersionId;
        this.path = path;
        this.contentType = contentType;
        this.content = content;
        this.sha256 = sha256;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getSkillVersionId() {
        return skillVersionId;
    }

    public String getPath() {
        return path;
    }

    public String getContentType() {
        return contentType;
    }

    public String getContent() {
        return content;
    }

    public String getSha256() {
        return sha256;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
