package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_tool_call")
public class AssistantToolCallEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(nullable = false)
    private int iteration;

    @Column(name = "tool_name", nullable = false, length = 64)
    private String toolName;

    @Column(name = "arguments_json", nullable = false, columnDefinition = "TEXT")
    private String argumentsJson;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "requires_approval", nullable = false)
    private boolean requiresApproval;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "decided_by_user_id")
    private Long decidedByUserId;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantToolCallEntity() {
    }

    public AssistantToolCallEntity(
            long runId,
            long sessionId,
            long ownerUserId,
            int iteration,
            String toolName,
            String argumentsJson,
            String status,
            boolean requiresApproval,
            Instant now) {
        this.runId = runId;
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.iteration = iteration;
        this.toolName = toolName;
        this.argumentsJson = argumentsJson;
        this.status = status;
        this.requiresApproval = requiresApproval;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markApproved(long userId, Instant now) {
        this.status = "APPROVED";
        this.decidedByUserId = userId;
        this.decidedAt = now;
        this.updatedAt = now;
    }

    public void markRejected(long userId, Instant now) {
        this.status = "REJECTED";
        this.decidedByUserId = userId;
        this.decidedAt = now;
        this.updatedAt = now;
    }

    public void markSucceeded(String resultJson, Instant now) {
        this.status = "SUCCEEDED";
        this.resultJson = resultJson;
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

    public void markCancelled(Instant now) {
        this.status = "CANCELLED";
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getRunId() {
        return runId;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public int getIteration() {
        return iteration;
    }

    public String getToolName() {
        return toolName;
    }

    public String getArgumentsJson() {
        return argumentsJson;
    }

    public String getStatus() {
        return status;
    }

    public boolean isRequiresApproval() {
        return requiresApproval;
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

    public Long getDecidedByUserId() {
        return decidedByUserId;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
