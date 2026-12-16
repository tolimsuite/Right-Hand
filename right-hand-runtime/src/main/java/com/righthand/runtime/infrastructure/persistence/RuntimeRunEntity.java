package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_run")
public class RuntimeRunEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_type", nullable = false, length = 16)
    private String memberType;

    @Column(name = "member_id", nullable = false)
    private long memberId;

    @Column(name = "member_code", nullable = false, length = 128)
    private String memberCode;

    @Column(name = "member_version_id", nullable = false)
    private long memberVersionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "model_code", length = 128)
    private String modelCode;

    @Column(name = "capability_code", length = 100)
    private String capabilityCode;

    @Column(name = "client_request_id", nullable = false, length = 64)
    private String clientRequestId;

    @Column(columnDefinition = "TEXT")
    private String prompt;

    @Column(name = "input_json", columnDefinition = "TEXT")
    private String inputJson;

    @Column(name = "output_text", columnDefinition = "TEXT")
    private String outputText;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "delegated_run_id")
    private Long delegatedRunId;

    @Column(name = "parent_run_id")
    private Long parentRunId;

    @Column(name = "project_id")
    private Long projectId;

    @Column(name = "episode_id")
    private Long episodeId;

    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected RuntimeRunEntity() {
    }

    public RuntimeRunEntity(
            String memberType, long memberId, String memberCode, long memberVersionId,
            long ownerUserId, String modelCode, String capabilityCode, String clientRequestId,
            String prompt, String inputJson, Long parentRunId, Long projectId, Long episodeId,
            Long workspaceId, Instant now) {
        this.memberType = memberType;
        this.memberId = memberId;
        this.memberCode = memberCode;
        this.memberVersionId = memberVersionId;
        this.ownerUserId = ownerUserId;
        this.modelCode = modelCode;
        this.capabilityCode = capabilityCode;
        this.clientRequestId = clientRequestId;
        this.prompt = prompt;
        this.inputJson = inputJson;
        this.parentRunId = parentRunId;
        this.projectId = projectId;
        this.episodeId = episodeId;
        this.workspaceId = workspaceId;
        this.status = "RUNNING";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void setDelegatedRunId(Long delegatedRunId) {
        this.delegatedRunId = delegatedRunId;
    }

    public void markWaitingInput(Instant now) {
        this.status = "WAITING_INPUT";
        this.updatedAt = now;
    }

    public void markRunning(Instant now) {
        this.status = "RUNNING";
        this.updatedAt = now;
    }

    public void markSucceeded(String outputText, Instant now) {
        this.status = "SUCCEEDED";
        this.outputText = outputText;
        this.errorCode = null;
        this.errorMessage = null;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markFailed(String errorCode, String errorMessage, Instant now) {
        this.status = "FAILED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markCancelled(String errorCode, String errorMessage, Instant now) {
        this.status = "CANCELLED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void updateInput(String inputJson, Instant now) {
        this.inputJson = inputJson;
        this.updatedAt = now;
    }

    public void updateOutput(String outputText, Instant now) {
        this.outputText = outputText;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getMemberType() { return memberType; }
    public long getMemberId() { return memberId; }
    public String getMemberCode() { return memberCode; }
    public long getMemberVersionId() { return memberVersionId; }
    public long getOwnerUserId() { return ownerUserId; }
    public String getModelCode() { return modelCode; }
    public String getCapabilityCode() { return capabilityCode; }
    public String getClientRequestId() { return clientRequestId; }
    public String getPrompt() { return prompt; }
    public String getInputJson() { return inputJson; }
    public String getOutputText() { return outputText; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public String getStatus() { return status; }
    public Long getDelegatedRunId() { return delegatedRunId; }
    public Long getParentRunId() { return parentRunId; }
    public Long getProjectId() { return projectId; }
    public Long getEpisodeId() { return episodeId; }
    public Long getWorkspaceId() { return workspaceId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
