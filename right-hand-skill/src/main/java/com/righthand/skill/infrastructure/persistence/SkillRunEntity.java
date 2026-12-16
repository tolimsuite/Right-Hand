package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_run")
public class SkillRunEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "skill_id", nullable = false)
    private long skillId;

    @Column(name = "skill_version_id", nullable = false)
    private long skillVersionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;

    @Column(name = "client_request_id", nullable = false, length = 128)
    private String clientRequestId;

    @Column(name = "input_text", nullable = false, columnDefinition = "TEXT")
    private String inputText;

    @Column(name = "input_values_json", columnDefinition = "TEXT")
    private String inputValuesJson;

    @Column(name = "output_text", columnDefinition = "TEXT")
    private String outputText;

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

    @Column(name = "current_step", nullable = false)
    private int currentStep;

    @Column(name = "total_steps", nullable = false)
    private int totalSteps;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SkillRunEntity() {
    }

    private SkillRunEntity(
            long skillId,
            long skillVersionId,
            long ownerUserId,
            String modelCode,
            String clientRequestId,
            String inputText,
            String inputValuesJson,
            BigDecimal unitCost,
            String billingTraceId,
            String status,
            String billingStatus,
            int currentStep,
            int totalSteps,
            Instant now) {
        this.skillId = skillId;
        this.skillVersionId = skillVersionId;
        this.ownerUserId = ownerUserId;
        this.modelCode = modelCode;
        this.clientRequestId = clientRequestId;
        this.inputText = inputText;
        this.inputValuesJson = inputValuesJson;
        this.unitCost = unitCost;
        this.actualCost = BigDecimal.ZERO.setScale(4);
        this.billingTraceId = billingTraceId;
        this.status = status;
        this.billingStatus = billingStatus;
        this.currentStep = currentStep;
        this.totalSteps = totalSteps;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static SkillRunEntity running(
            long skillId,
            long skillVersionId,
            long ownerUserId,
            String modelCode,
            String clientRequestId,
            String inputText,
            String inputValuesJson,
            BigDecimal unitCost,
            String billingTraceId,
            int currentStep,
            int totalSteps,
            Instant now) {
        return new SkillRunEntity(
                skillId,
                skillVersionId,
                ownerUserId,
                modelCode,
                clientRequestId,
                inputText,
                inputValuesJson,
                unitCost,
                billingTraceId,
                "RUNNING",
                "FROZEN",
                currentStep,
                totalSteps,
                now);
    }

    public static SkillRunEntity waitingForInput(
            long skillId,
            long skillVersionId,
            long ownerUserId,
            String modelCode,
            String clientRequestId,
            String inputText,
            String inputValuesJson,
            BigDecimal unitCost,
            String billingTraceId,
            int totalSteps,
            Instant now) {
        return new SkillRunEntity(
                skillId,
                skillVersionId,
                ownerUserId,
                modelCode,
                clientRequestId,
                inputText,
                inputValuesJson,
                unitCost,
                billingTraceId,
                "WAITING_INPUT",
                "UNBILLED",
                0,
                totalSteps,
                now);
    }

    public void markRunning(Instant now) {
        this.status = "RUNNING";
        this.billingStatus = "FROZEN";
        this.updatedAt = now;
    }

    public void markSucceeded(String outputText, BigDecimal actualCost, Instant now) {
        this.status = "SUCCEEDED";
        this.billingStatus = "SETTLED";
        this.outputText = outputText;
        this.actualCost = actualCost;
        this.errorCode = null;
        this.errorMessage = null;
        this.currentStep = this.totalSteps;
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
        if ("FROZEN".equals(this.billingStatus)) {
            this.billingStatus = "REFUNDED";
        }
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.updatedAt = now;
    }

    public void updateInputValues(String inputValuesJson, Instant now) {
        this.inputValuesJson = inputValuesJson;
        this.updatedAt = now;
    }

    public void advanceToStep(int stepNo, Instant now) {
        this.currentStep = stepNo;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getSkillId() {
        return skillId;
    }

    public long getSkillVersionId() {
        return skillVersionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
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

    public String getInputValuesJson() {
        return inputValuesJson;
    }

    public String getOutputText() {
        return outputText;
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

    public int getCurrentStep() {
        return currentStep;
    }

    public int getTotalSteps() {
        return totalSteps;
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
