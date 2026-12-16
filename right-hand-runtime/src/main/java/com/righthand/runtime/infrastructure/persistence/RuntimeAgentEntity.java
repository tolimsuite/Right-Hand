package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_agent")
public class RuntimeAgentEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_code", nullable = false, length = 64)
    private String agentCode;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "icon_url", length = 1024)
    private String iconUrl;

    @Column(nullable = false, length = 16)
    private String visibility;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "current_version_id")
    private Long currentVersionId;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RuntimeAgentEntity() {
    }

    public RuntimeAgentEntity(
            String agentCode, String name, String description, String iconUrl,
            String visibility, String status, long ownerUserId, Instant now) {
        this.agentCode = agentCode;
        this.name = name;
        this.description = description;
        this.iconUrl = iconUrl;
        this.visibility = visibility;
        this.status = status;
        this.ownerUserId = ownerUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateIdentity(
            String name, String description, String iconUrl, String visibility, Instant now) {
        this.name = name;
        this.description = description;
        this.iconUrl = iconUrl;
        this.visibility = visibility;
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

    public Long getId() { return id; }
    public String getAgentCode() { return agentCode; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getIconUrl() { return iconUrl; }
    public String getVisibility() { return visibility; }
    public String getStatus() { return status; }
    public long getOwnerUserId() { return ownerUserId; }
    public Long getCurrentVersionId() { return currentVersionId; }
    public Instant getDeletedAt() { return deletedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
