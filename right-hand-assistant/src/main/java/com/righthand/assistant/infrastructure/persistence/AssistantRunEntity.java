package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_run")
public class AssistantRunEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "user_message_id", nullable = false)
    private long userMessageId;

    @Column(name = "assistant_message_id")
    private Long assistantMessageId;

    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;

    @Column(nullable = false, length = 32)
    private String kind;

    @Column(name = "plan_json", columnDefinition = "TEXT")
    private String planJson;

    @Column(name = "iteration_count", nullable = false)
    private int iterationCount;

    @Column(name = "max_steps", nullable = false)
    private int maxSteps;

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

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantRunEntity() {
    }

    public AssistantRunEntity(
            long sessionId,
            long ownerUserId,
            long userMessageId,
            String modelCode,
            BigDecimal unitCost,
            String billingTraceId,
            Instant now) {
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.userMessageId = userMessageId;
        this.modelCode = modelCode;
        this.kind = "COMPLETION";
        this.iterationCount = 0;
        this.maxSteps = 1;
        this.status = "RUNNING";
        this.billingStatus = "FROZEN";
        this.unitCost = unitCost;
        this.actualCost = BigDecimal.ZERO.setScale(4);
        this.billingTraceId = billingTraceId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static AssistantRunEntity agent(
            long sessionId,
            long ownerUserId,
            long userMessageId,
            String modelCode,
            BigDecimal unitCost,
            String billingTraceId,
            int maxSteps,
            Instant now) {
        AssistantRunEntity run = new AssistantRunEntity(
                sessionId, ownerUserId, userMessageId, modelCode, unitCost, billingTraceId, now);
        run.kind = "AGENT";
        run.maxSteps = maxSteps;
        return run;
    }

    public void recordPlan(String planJson, int iterationCount, Instant now) {
        this.planJson = planJson;
        this.iterationCount = iterationCount;
        this.updatedAt = now;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public void markWaitingApproval(Instant now) {
        this.status = "WAITING_APPROVAL";
        this.updatedAt = now;
    }

    public void markRunning(Instant now) {
        this.status = "RUNNING";
        this.updatedAt = now;
    }

    public void markPaused(Instant now) {
        this.status = "PAUSED";
        this.updatedAt = now;
    }

    public void markWaitingInput(Instant now) {
        this.status = "WAITING_INPUT";
        this.updatedAt = now;
    }

    public void markSucceeded(long assistantMessageId, BigDecimal actualCost, Instant now) {
        this.status = "SUCCEEDED";
        this.billingStatus = "SETTLED";
        this.assistantMessageId = assistantMessageId;
        this.actualCost = actualCost;
        this.errorCode = null;
        this.errorMessage = null;
        this.updatedAt = now;
    }

    public void markFailed(String errorCode, String errorMessage, Instant now) {
        this.status = "FAILED";
        this.billingStatus = "REFUNDED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.updatedAt = now;
    }

    public void markCancelled(String errorCode, String errorMessage, Instant now) {
        this.status = "CANCELLED";
        this.billingStatus = "REFUNDED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public long getUserMessageId() {
        return userMessageId;
    }

    public Long getAssistantMessageId() {
        return assistantMessageId;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getKind() {
        return kind;
    }

    public String getPlanJson() {
        return planJson;
    }

    public int getIterationCount() {
        return iterationCount;
    }

    public int getMaxSteps() {
        return maxSteps;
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
}
