package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_extraction_generation")
public class AssetExtractionGenerationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false)
    private long jobId;

    @Column(name = "generation_task_id", nullable = false)
    private long generationTaskId;

    @Column(name = "item_key", length = 128)
    private String itemKey;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "result_asset_id")
    private Long resultAssetId;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssetExtractionGenerationEntity() {
    }

    public AssetExtractionGenerationEntity(long jobId, long generationTaskId, String itemKey, Instant now) {
        this.jobId = jobId;
        this.generationTaskId = generationTaskId;
        this.itemKey = itemKey;
        this.status = "DISPATCHED";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String getStatus() {
        return status;
    }

    public Long getResultAssetId() {
        return resultAssetId;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void markSucceeded(long assetId, Instant now) {
        this.status = "SUCCEEDED";
        this.resultAssetId = assetId;
        this.updatedAt = now;
    }

    public void markFailed(String code, Instant now) {
        this.status = "FAILED";
        this.errorCode = code;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getJobId() {
        return jobId;
    }

    public long getGenerationTaskId() {
        return generationTaskId;
    }

    public String getItemKey() {
        return itemKey;
    }
}
