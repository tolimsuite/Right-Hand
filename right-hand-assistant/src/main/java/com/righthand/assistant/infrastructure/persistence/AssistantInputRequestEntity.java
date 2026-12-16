package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_input_request")
public class AssistantInputRequestEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "run_id")
    private Long runId;

    @Column(nullable = false, length = 2000)
    private String prompt;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "draft_json", columnDefinition = "TEXT")
    private String draftJson;

    @Column(name = "view_json", columnDefinition = "TEXT")
    private String viewJson;

    @Column(name = "submitted_json", columnDefinition = "TEXT")
    private String submittedJson;

    @Column(name = "suspended_reason", length = 500)
    private String suspendedReason;

    @Column(nullable = false)
    private long revision;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantInputRequestEntity() {
    }

    public AssistantInputRequestEntity(
            long sessionId, long ownerUserId, Long runId, String prompt, Instant now) {
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.runId = runId;
        this.prompt = prompt;
        this.status = "OPEN";
        this.revision = 1L;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void saveDraft(String json, Instant now) {
        this.draftJson = json;
        this.revision++;
        this.updatedAt = now;
    }

    public void saveView(String json, Instant now) {
        this.viewJson = json;
        this.revision++;
        this.updatedAt = now;
    }

    public void submit(String json, Instant now) {
        this.submittedJson = json;
        this.status = "SUBMITTED";
        this.submittedAt = now;
        this.revision++;
        this.updatedAt = now;
    }

    public void suspend(String reason, Instant now) {
        this.status = "SUSPENDED";
        this.suspendedReason = reason;
        this.revision++;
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

    public Long getRunId() {
        return runId;
    }

    public String getPrompt() {
        return prompt;
    }

    public String getStatus() {
        return status;
    }

    public String getDraftJson() {
        return draftJson;
    }

    public String getViewJson() {
        return viewJson;
    }

    public String getSubmittedJson() {
        return submittedJson;
    }

    public String getSuspendedReason() {
        return suspendedReason;
    }

    public long getRevision() {
        return revision;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
