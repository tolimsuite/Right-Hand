package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_run_step")
public class SkillRunStepEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "step_no", nullable = false)
    private int stepNo;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String instruction;

    @Column(name = "output_text", columnDefinition = "TEXT")
    private String outputText;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SkillRunStepEntity() {
    }

    public SkillRunStepEntity(
            long runId,
            int stepNo,
            String instruction,
            String outputText,
            String status,
            String errorCode,
            String errorMessage,
            Instant now) {
        this.runId = runId;
        this.stepNo = stepNo;
        this.instruction = instruction;
        this.outputText = outputText;
        this.status = status;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getRunId() {
        return runId;
    }

    public int getStepNo() {
        return stepNo;
    }

    public String getInstruction() {
        return instruction;
    }

    public String getOutputText() {
        return outputText;
    }

    public String getStatus() {
        return status;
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
