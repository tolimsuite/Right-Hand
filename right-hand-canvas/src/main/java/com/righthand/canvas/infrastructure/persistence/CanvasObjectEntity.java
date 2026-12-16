package com.righthand.canvas.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_canvas_object")
public class CanvasObjectEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "workspace_id", nullable = false)
    private long workspaceId;

    @Column(name = "object_id", nullable = false, length = 128)
    private String objectId;

    @Column(name = "object_type", nullable = false, length = 32)
    private String objectType;

    @Column(length = 255)
    private String title;

    @Column(name = "text_content", columnDefinition = "TEXT")
    private String textContent;

    @Column(columnDefinition = "TEXT")
    private String prompt;

    @Column(name = "asset_id")
    private Long assetId;

    @Column(precision = 14, scale = 3)
    private BigDecimal x;

    @Column(precision = 14, scale = 3)
    private BigDecimal y;

    @Column(precision = 14, scale = 3)
    private BigDecimal width;

    @Column(precision = 14, scale = 3)
    private BigDecimal height;

    @Column(nullable = false)
    private long version;

    @Column(nullable = false)
    private boolean deleted;

    @Column(name = "updated_by_user_id", nullable = false)
    private long updatedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CanvasObjectEntity() {
    }

    public CanvasObjectEntity(
            long workspaceId,
            String objectId,
            String objectType,
            String title,
            String textContent,
            String prompt,
            Long assetId,
            BigDecimal x,
            BigDecimal y,
            BigDecimal width,
            BigDecimal height,
            long updatedByUserId,
            Instant now) {
        this.workspaceId = workspaceId;
        this.objectId = objectId;
        this.objectType = objectType;
        this.title = title;
        this.textContent = textContent;
        this.prompt = prompt;
        this.assetId = assetId;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.version = 1L;
        this.deleted = false;
        this.updatedByUserId = updatedByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            String objectType,
            String title,
            String textContent,
            String prompt,
            Long assetId,
            BigDecimal x,
            BigDecimal y,
            BigDecimal width,
            BigDecimal height,
            long updatedByUserId,
            Instant now) {
        this.objectType = objectType;
        this.title = title;
        this.textContent = textContent;
        this.prompt = prompt;
        this.assetId = assetId;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.version += 1L;
        this.deleted = false;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public void markDeleted(long updatedByUserId, Instant now) {
        this.deleted = true;
        this.version += 1L;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public void bindGenerationResult(long assetId, long updatedByUserId, Instant now) {
        this.assetId = assetId;
        this.version += 1L;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getWorkspaceId() {
        return workspaceId;
    }

    public String getObjectId() {
        return objectId;
    }

    public String getObjectType() {
        return objectType;
    }

    public String getTitle() {
        return title;
    }

    public String getTextContent() {
        return textContent;
    }

    public String getPrompt() {
        return prompt;
    }

    public Long getAssetId() {
        return assetId;
    }

    public BigDecimal getX() {
        return x;
    }

    public BigDecimal getY() {
        return y;
    }

    public BigDecimal getWidth() {
        return width;
    }

    public BigDecimal getHeight() {
        return height;
    }

    public long getVersion() {
        return version;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
