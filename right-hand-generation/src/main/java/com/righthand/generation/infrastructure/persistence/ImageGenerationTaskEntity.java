package com.righthand.generation.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_image_generation_task")
public class ImageGenerationTaskEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(name = "node_id", length = 128)
    private String nodeId;

    @Column(name = "model_id", nullable = false)
    private long modelId;

    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String prompt;

    @Column(nullable = false, length = 32)
    private String size;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "billing_status", nullable = false, length = 32)
    private String billingStatus;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "frozen_amount", nullable = false, precision = 18, scale = 4)
    private BigDecimal frozenAmount;

    @Column(name = "actual_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal actualCost;

    @Column(name = "billing_trace_id", nullable = false, length = 64)
    private String billingTraceId;

    @Column(name = "result_asset_id")
    private Long resultAssetId;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ImageGenerationTaskEntity() {
    }

    public ImageGenerationTaskEntity(
            long ownerUserId,
            long modelId,
            String modelCode,
            String prompt,
            String size,
            String idempotencyKey,
            String requestHash,
            BigDecimal unitCost,
            String billingTraceId,
            Instant now) {
        this(ownerUserId, modelId, modelCode, prompt, size, idempotencyKey, requestHash,
                unitCost, billingTraceId, now, null, null, null);
    }

    public ImageGenerationTaskEntity(
            long ownerUserId,
            long modelId,
            String modelCode,
            String prompt,
            String size,
            String idempotencyKey,
            String requestHash,
            BigDecimal unitCost,
            String billingTraceId,
            Instant now,
            Long projectId,
            Long workspaceId,
            String nodeId) {
        if ((workspaceId == null) != (nodeId == null)) {
            throw new IllegalArgumentException("workspaceId and nodeId must be present together.");
        }
        if ((workspaceId == null) != (projectId == null)) {
            throw new IllegalArgumentException("projectId and workspaceId must be present together.");
        }
        this.ownerUserId = ownerUserId;
        this.projectId = projectId;
        this.workspaceId = workspaceId;
        this.nodeId = nodeId;
        this.modelId = modelId;
        this.modelCode = modelCode;
        this.prompt = prompt;
        this.size = size;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.status = "PENDING";
        this.billingStatus = "INIT";
        this.unitCost = unitCost;
        this.frozenAmount = BigDecimal.ZERO.setScale(4);
        this.actualCost = BigDecimal.ZERO.setScale(4);
        this.billingTraceId = billingTraceId;
        this.attemptCount = 0;
        this.nextAttemptAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markFrozen(BigDecimal amount, Instant now) {
        this.billingStatus = "FROZEN";
        this.frozenAmount = amount;
        this.updatedAt = now;
    }

    public void markProcessing(Instant now) {
        this.status = "PROCESSING";
        this.attemptCount += 1;
        this.nextAttemptAt = null;
        this.updatedAt = now;
    }

    public void markRetryScheduled(Instant nextAttemptAt, Instant now) {
        this.status = "PENDING";
        this.nextAttemptAt = nextAttemptAt;
        this.updatedAt = now;
    }

    public void markSucceeded(long assetId, BigDecimal actualCost, Instant now) {
        this.status = "SUCCEEDED";
        this.resultAssetId = assetId;
        this.actualCost = actualCost;
        this.billingStatus = "SETTLED";
        this.errorCode = null;
        this.errorMessage = null;
        this.updatedAt = now;
    }

    public void markFailed(String errorCode, String errorMessage, Instant now) {
        this.status = "FAILED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.updatedAt = now;
    }

    public void markRefunded(Instant now) {
        this.billingStatus = "REFUNDED";
        this.updatedAt = now;
    }

    public void markCancelled(String errorCode, String errorMessage, Instant now) {
        this.status = "CANCELLED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.nextAttemptAt = null;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public String getNodeId() {
        return nodeId;
    }

    public long getModelId() {
        return modelId;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getPrompt() {
        return prompt;
    }

    public String getSize() {
        return size;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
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

    public BigDecimal getFrozenAmount() {
        return frozenAmount;
    }

    public BigDecimal getActualCost() {
        return actualCost;
    }

    public String getBillingTraceId() {
        return billingTraceId;
    }

    public Long getResultAssetId() {
        return resultAssetId;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
