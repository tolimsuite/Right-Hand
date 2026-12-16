package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_style_analysis")
public class AssetStyleAnalysisEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "request_id", nullable = false, length = 64)
    private String requestId;

    @Column(name = "image_url", nullable = false, length = 1024)
    private String imageUrl;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "asset_name", length = 100)
    private String assetName;

    @Column(name = "personality_desc", length = 500)
    private String personalityDesc;

    @Column(name = "prompt_text", length = 4000)
    private String promptText;

    @Column(length = 500)
    private String remark;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected AssetStyleAnalysisEntity() {
    }

    public AssetStyleAnalysisEntity(long ownerUserId, String requestId, String imageUrl, Instant now) {
        this.ownerUserId = ownerUserId;
        this.requestId = requestId;
        this.imageUrl = imageUrl;
        this.status = "PENDING";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getStatus() {
        return status;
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

    public String getRemark() {
        return remark;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public boolean isActive() {
        return "PENDING".equals(status) || "PROCESSING".equals(status);
    }
}
