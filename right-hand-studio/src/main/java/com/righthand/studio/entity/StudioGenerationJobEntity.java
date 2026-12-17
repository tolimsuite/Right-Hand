package com.righthand.studio.entity;

import com.righthand.studio.service.generation.StudioGenerationBillingStatus;
import com.righthand.studio.service.generation.StudioGenerationJobStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_studio_generation_job")
public class StudioGenerationJobEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "episode_id", nullable = false)
    private long episodeId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(nullable = false, length = 32)
    private String stage;

    @Column(name = "artifact_type", nullable = false, length = 32)
    private String artifactType;

    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;

    @Column(name = "client_request_id", nullable = false, length = 128)
    private String clientRequestId;

    @Column(name = "input_text", nullable = false, columnDefinition = "TEXT")
    private String inputText;

    @Column(length = 32)
    private String size;

    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(name = "node_id", length = 128)
    private String nodeId;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "billing_status", nullable = false, length = 32)
    private String billingStatus;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "actual_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal actualCost;

    @Column(name = "billing_trace_id", nullable = false, length = 64)
    private String billingTraceId;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber;

    @Column(name = "applied_stage_revision")
    private Long appliedStageRevision;

    @Column(name = "generation_task_id")
    private Long generationTaskId;

    @Column(name = "result_asset_id")
    private Long resultAssetId;

    @Column(name = "result_text", columnDefinition = "TEXT")
    private String resultText;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected StudioGenerationJobEntity() {
    }

    public StudioGenerationJobEntity(
            long episodeId,
            long ownerUserId,
            String stage,
            String artifactType,
            String modelCode,
            String clientRequestId,
            String inputText,
            String size,
            Long workspaceId,
            String nodeId,
            String billingTraceId,
            BigDecimal unitCost,
            Instant now) {
        if ((workspaceId == null) != (nodeId == null)) {
            throw new IllegalArgumentException("workspaceId and nodeId must be present together.");
        }
        this.episodeId = episodeId;
        this.ownerUserId = ownerUserId;
        this.stage = stage;
        this.artifactType = artifactType;
        this.modelCode = modelCode;
        this.clientRequestId = clientRequestId;
        this.inputText = inputText;
        this.size = size;
        this.workspaceId = workspaceId;
        this.nodeId = nodeId;
        this.status = StudioGenerationJobStatus.PENDING.name();
        this.billingStatus = StudioGenerationBillingStatus.UNBILLED.name();
        this.unitCost = unitCost;
        this.actualCost = BigDecimal.ZERO.setScale(4);
        this.billingTraceId = billingTraceId;
        this.attemptNumber = 1;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markProcessing(Instant now) {
        this.status = StudioGenerationJobStatus.PROCESSING.name();
        this.billingStatus = unitCost.signum() > 0
                ? StudioGenerationBillingStatus.FROZEN.name()
                : StudioGenerationBillingStatus.UNBILLED.name();
        this.updatedAt = now;
    }

    public void markDelegatedImage(Instant now) {
        this.status = StudioGenerationJobStatus.PENDING.name();
        this.billingStatus = StudioGenerationBillingStatus.DELEGATED.name();
        this.updatedAt = now;
    }

    public void attachGenerationTask(long taskId, Instant now) {
        if (generationTaskId != null) {
            throw new IllegalStateException("Studio generation job already has a generation task: " + id);
        }
        this.generationTaskId = taskId;
        this.updatedAt = now;
    }

    public void markSucceeded(
            String newResultText,
            String newResultJson,
            Long newResultAssetId,
            BigDecimal newActualCost,
            StudioGenerationBillingStatus newBillingStatus,
            Instant now) {
        this.status = StudioGenerationJobStatus.SUCCEEDED.name();
        this.billingStatus = newBillingStatus.name();
        this.resultText = newResultText;
        this.resultJson = newResultJson;
        this.resultAssetId = newResultAssetId;
        this.actualCost = newActualCost;
        this.errorCode = null;
        this.errorMessage = null;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markFailed(
            String newErrorCode,
            String newErrorMessage,
            BigDecimal newActualCost,
            StudioGenerationBillingStatus newBillingStatus,
            Instant now) {
        this.status = StudioGenerationJobStatus.FAILED.name();
        this.billingStatus = newBillingStatus.name();
        this.actualCost = newActualCost;
        this.errorCode = newErrorCode;
        this.errorMessage = newErrorMessage;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markDelegatedSucceeded(
            long newResultAssetId, String newResultJson, BigDecimal newActualCost, Instant now) {
        this.status = StudioGenerationJobStatus.SUCCEEDED.name();
        this.resultAssetId = newResultAssetId;
        this.resultJson = newResultJson;
        this.actualCost = newActualCost;
        this.errorCode = null;
        this.errorMessage = null;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markDelegatedFailed(
            String newErrorCode, String newErrorMessage, BigDecimal newActualCost, Instant now) {
        this.status = StudioGenerationJobStatus.FAILED.name();
        this.actualCost = newActualCost;
        this.errorCode = newErrorCode;
        this.errorMessage = newErrorMessage;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markCancelled(
            String newErrorCode,
            String newErrorMessage,
            BigDecimal newActualCost,
            StudioGenerationBillingStatus newBillingStatus,
            Instant now) {
        this.status = StudioGenerationJobStatus.CANCELLED.name();
        this.billingStatus = newBillingStatus.name();
        this.actualCost = newActualCost;
        this.errorCode = newErrorCode;
        this.errorMessage = newErrorMessage;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void prepareDirectRetry(
            String newModelCode, String newBillingTraceId, BigDecimal newUnitCost, Instant now) {
        resetForRetry(newModelCode, newBillingTraceId, newUnitCost, now);
        this.status = StudioGenerationJobStatus.PROCESSING.name();
        this.billingStatus = newUnitCost.signum() > 0
                ? StudioGenerationBillingStatus.FROZEN.name()
                : StudioGenerationBillingStatus.UNBILLED.name();
    }

    public void prepareImageRetry(
            String newModelCode, String newBillingTraceId, BigDecimal newUnitCost, Instant now) {
        resetForRetry(newModelCode, newBillingTraceId, newUnitCost, now);
        this.status = StudioGenerationJobStatus.PENDING.name();
        this.billingStatus = StudioGenerationBillingStatus.DELEGATED.name();
    }

    private void resetForRetry(
            String newModelCode, String newBillingTraceId, BigDecimal newUnitCost, Instant now) {
        this.attemptNumber = this.attemptNumber + 1;
        this.modelCode = newModelCode;
        this.billingTraceId = newBillingTraceId;
        this.unitCost = newUnitCost;
        this.actualCost = BigDecimal.ZERO.setScale(4);
        this.generationTaskId = null;
        this.resultAssetId = null;
        this.resultText = null;
        this.resultJson = null;
        this.errorCode = null;
        this.errorMessage = null;
        this.completedAt = null;
        this.appliedStageRevision = null;
        this.updatedAt = now;
    }

    public void recordAppliedStageRevision(long revision) {
        if (appliedStageRevision != null) {
            throw new IllegalStateException(
                    "Studio generation job already applied a stage revision: " + id);
        }
        this.appliedStageRevision = revision;
    }

    public Long getId() {
        return id;
    }

    public long getEpisodeId() {
        return episodeId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getStage() {
        return stage;
    }

    public String getArtifactType() {
        return artifactType;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getClientRequestId() {
        return clientRequestId;
    }

    public String getInputText() {
        return inputText;
    }

    public String getSize() {
        return size;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public String getNodeId() {
        return nodeId;
    }

    public String getStatus() {
        return status;
    }

    public String getBillingStatus() {
        return billingStatus;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public BigDecimal getActualCost() {
        return actualCost;
    }

    public String getBillingTraceId() {
        return billingTraceId;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public Long getAppliedStageRevision() {
        return appliedStageRevision;
    }

    public Long getGenerationTaskId() {
        return generationTaskId;
    }

    public Long getResultAssetId() {
        return resultAssetId;
    }

    public String getResultText() {
        return resultText;
    }

    public String getResultJson() {
        return resultJson;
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

    public Instant getCompletedAt() {
        return completedAt;
    }
}
