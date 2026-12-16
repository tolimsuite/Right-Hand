package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_custom")
public class AssetCustomEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "asset_type", nullable = false, length = 32)
    private String assetType;

    @Column(name = "asset_name", nullable = false, length = 128)
    private String assetName;

    @Column(name = "personality_desc", columnDefinition = "TEXT")
    private String personalityDesc;

    @Column(name = "prompt_text", columnDefinition = "TEXT")
    private String promptText;

    @Column(name = "image_url", length = 1024)
    private String imageUrl;

    @Column(name = "asset_id")
    private Long assetId;

    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(length = 500)
    private String remark;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected AssetCustomEntity() {
    }

    public AssetCustomEntity(
            long ownerUserId,
            String assetType,
            String assetName,
            String personalityDesc,
            String promptText,
            String imageUrl,
            Long assetId,
            int sortOrder,
            String remark,
            Instant now) {
        this.ownerUserId = ownerUserId;
        this.assetType = assetType;
        this.assetName = assetName;
        this.personalityDesc = personalityDesc;
        this.promptText = promptText;
        this.imageUrl = imageUrl;
        this.assetId = assetId;
        this.sourceType = "USER";
        this.sortOrder = sortOrder;
        this.status = "ACTIVE";
        this.remark = remark;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getAssetType() {
        return assetType;
    }

    public String getAssetName() {
        return assetName;
    }

    public String getPersonalityDesc() {
        return personalityDesc;
    }

    public String getPromptText() {
        return promptText;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public Long getAssetId() {
        return assetId;
    }

    public String getSourceType() {
        return sourceType;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public String getStatus() {
        return status;
    }

    public String getRemark() {
        return remark;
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

    public void update(
            String assetType,
            String assetName,
            String personalityDesc,
            String promptText,
            String imageUrl,
            Long assetId,
            Integer sortOrder,
            String status,
            String remark,
            Instant now) {
        this.assetType = assetType;
        this.assetName = assetName;
        this.personalityDesc = personalityDesc;
        this.promptText = promptText;
        this.imageUrl = imageUrl;
        this.assetId = assetId;
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
        }
        this.status = status;
        this.remark = remark;
        this.updatedAt = now;
    }

    public void markDeleted(Instant now) {
        this.deletedAt = now;
        this.updatedAt = now;
        this.status = "DELETED";
    }
}
