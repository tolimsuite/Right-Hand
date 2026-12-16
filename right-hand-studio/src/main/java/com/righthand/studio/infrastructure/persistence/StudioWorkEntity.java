package com.righthand.studio.infrastructure.persistence;

import com.righthand.studio.service.StudioStage;
import com.righthand.studio.service.StudioWorkStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_studio_work")
public class StudioWorkEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 64)
    private String genre;

    @Column(length = 128)
    private String style;

    @Column(name = "aspect_ratio", length = 16)
    private String aspectRatio;

    @Column(name = "script_type", length = 32)
    private String scriptType;

    @Column(name = "creation_mode", length = 32)
    private String creationMode;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "current_step", nullable = false, length = 32)
    private String currentStep;

    @Column(nullable = false)
    private long version;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudioWorkEntity() {
    }

    public StudioWorkEntity(
            long ownerUserId,
            String title,
            String description,
            String genre,
            String style,
            String aspectRatio,
            String scriptType,
            String creationMode,
            Instant now) {
        this.ownerUserId = ownerUserId;
        this.title = title;
        this.description = description;
        this.genre = genre;
        this.style = style;
        this.aspectRatio = aspectRatio;
        this.scriptType = scriptType;
        this.creationMode = creationMode;
        this.status = StudioWorkStatus.DRAFT.name();
        this.currentStep = StudioStage.GLOBAL_SETTING.name();
        this.version = 1;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateMetadata(
            String title,
            String description,
            String genre,
            String style,
            String aspectRatio,
            String scriptType,
            String creationMode,
            StudioWorkStatus newStatus,
            Instant now) {
        this.title = title;
        this.description = description;
        this.genre = genre;
        this.style = style;
        this.aspectRatio = aspectRatio;
        this.scriptType = scriptType;
        this.creationMode = creationMode;
        if (newStatus != null) {
            this.status = newStatus.name();
        }
        touch(now);
    }

    public void advance(StudioStage stage, StudioWorkStatus newStatus, Instant now) {
        this.currentStep = stage.name();
        if (newStatus != null) {
            this.status = newStatus.name();
        }
        touch(now);
    }

    public void touch(Instant now) {
        this.updatedAt = now;
        this.version = this.version + 1;
    }

    public void markDeleted(Instant now) {
        this.deletedAt = now;
        touch(now);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getGenre() {
        return genre;
    }

    public String getStyle() {
        return style;
    }

    public String getAspectRatio() {
        return aspectRatio;
    }

    public String getScriptType() {
        return scriptType;
    }

    public String getCreationMode() {
        return creationMode;
    }

    public String getStatus() {
        return status;
    }

    public String getCurrentStep() {
        return currentStep;
    }

    public long getVersion() {
        return version;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
