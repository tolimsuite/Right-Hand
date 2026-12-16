package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_extraction_job")
public class AssetExtractionJobEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "job_type", nullable = false, length = 40)
    private String jobType;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "episode_id")
    private Long episodeId;

    @Column(name = "input_snapshot", columnDefinition = "TEXT")
    private String inputSnapshot;

    @Column(name = "result_data", columnDefinition = "TEXT")
    private String resultData;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected AssetExtractionJobEntity() {
    }

    public AssetExtractionJobEntity(
            long ownerUserId,
            String jobType,
            Long projectId,
            Long episodeId,
            String inputSnapshot,
            Instant now) {
        this.ownerUserId = ownerUserId;
        this.jobType = jobType;
        this.status = "PENDING";
        this.projectId = projectId;
        this.episodeId = episodeId;
        this.inputSnapshot = inputSnapshot;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getJobType() {
        return jobType;
    }

    public String getStatus() {
        return status;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getEpisodeId() {
        return episodeId;
    }

    public String getInputSnapshot() {
        return inputSnapshot;
    }

    public String getResultData() {
        return resultData;
    }

    public String getErrorCode() {
        return errorCode;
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

    public void markDispatched(String resultData, Instant now) {
        this.status = "DISPATCHED";
        this.resultData = resultData;
        this.updatedAt = now;
    }

    public void markPending(String errorCode, String errorMessage, Instant now) {
        this.status = "PENDING";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.updatedAt = now;
    }

    public void markFailed(String errorCode, String errorMessage, Instant now) {
        this.status = "FAILED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.updatedAt = now;
        this.finishedAt = now;
    }

    public void markSucceeded(String resultData, Instant now) {
        this.status = "SUCCEEDED";
        this.resultData = resultData;
        this.errorCode = null;
        this.errorMessage = null;
        this.updatedAt = now;
        this.finishedAt = now;
    }
}
