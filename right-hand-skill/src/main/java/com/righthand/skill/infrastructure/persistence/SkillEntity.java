package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill")
public class SkillEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 128)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "icon_url", length = 1024)
    private String iconUrl;

    @Column(name = "capability_description", columnDefinition = "TEXT")
    private String capabilityDescription;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(nullable = false, length = 16)
    private String visibility;

    @Column(name = "invocation_scope", nullable = false, length = 16)
    private String invocationScope;

    @Column(name = "current_version_id")
    private Long currentVersionId;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "moderation_reason", length = 500)
    private String moderationReason;

    @Column(name = "cover_url", length = 1024)
    private String coverUrl;

    @Column(name = "cover_alt_text", length = 500)
    private String coverAltText;

    @Column(name = "cover_width")
    private Integer coverWidth;

    @Column(name = "cover_height")
    private Integer coverHeight;

    @Column(name = "owner_user_id")
    private Long ownerUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SkillEntity() {
    }

    public SkillEntity(
            String code,
            String name,
            String description,
            String status,
            Long ownerUserId,
            Instant now) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.status = status;
        this.visibility = "PUBLIC";
        this.invocationScope = "ENTRYPOINT";
        this.ownerUserId = ownerUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public SkillEntity(
            String code,
            String name,
            String description,
            String capabilityDescription,
            String iconUrl,
            String visibility,
            String invocationScope,
            String status,
            Long ownerUserId,
            Instant now) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.capabilityDescription = capabilityDescription;
        this.iconUrl = iconUrl;
        this.visibility = visibility;
        this.invocationScope = invocationScope;
        this.status = status;
        this.ownerUserId = ownerUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateIdentity(
            String name,
            String description,
            String capabilityDescription,
            String iconUrl,
            String visibility,
            String invocationScope,
            Instant now) {
        this.name = name;
        this.description = description;
        this.capabilityDescription = capabilityDescription;
        this.iconUrl = iconUrl;
        this.visibility = visibility;
        this.invocationScope = invocationScope;
        this.updatedAt = now;
    }

    public void updateStatus(String status, Instant now) {
        this.status = status;
        this.updatedAt = now;
    }

    public void activateVersion(Long versionId, Instant now) {
        this.currentVersionId = versionId;
        this.updatedAt = now;
    }

    public void markDeleted(Instant now) {
        this.deletedAt = now;
        this.status = "DISABLED";
        this.updatedAt = now;
    }

    public void markRestored(Instant now) {
        this.deletedAt = null;
        this.status = "DISABLED";
        this.updatedAt = now;
    }

    public void updateCover(String coverUrl, String coverAltText, Integer width, Integer height, Instant now) {
        this.coverUrl = coverUrl;
        this.coverAltText = coverAltText;
        this.coverWidth = width;
        this.coverHeight = height;
        this.updatedAt = now;
    }

    public void moderateUnpublish(String reason, Instant now) {
        this.visibility = "PRIVATE";
        this.moderationReason = reason;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getIconUrl() {
        return iconUrl;
    }

    public String getCapabilityDescription() {
        return capabilityDescription;
    }

    public String getStatus() {
        return status;
    }

    public String getVisibility() {
        return visibility;
    }

    public String getInvocationScope() {
        return invocationScope;
    }

    public Long getCurrentVersionId() {
        return currentVersionId;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public String getModerationReason() {
        return moderationReason;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public String getCoverAltText() {
        return coverAltText;
    }

    public Integer getCoverWidth() {
        return coverWidth;
    }

    public Integer getCoverHeight() {
        return coverHeight;
    }

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
