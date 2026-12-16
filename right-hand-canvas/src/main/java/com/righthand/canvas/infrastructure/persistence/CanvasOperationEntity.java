package com.righthand.canvas.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_canvas_operation")
public class CanvasOperationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "workspace_id", nullable = false)
    private long workspaceId;

    @Column(name = "operation_id", nullable = false, length = 128)
    private String operationId;

    @Column(name = "actor_user_id", nullable = false)
    private long actorUserId;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "workspace_revision", nullable = false)
    private long workspaceRevision;

    @Column(name = "event_seq", nullable = false)
    private long eventSeq;

    @Column(name = "operation_type", nullable = false, length = 32)
    private String operationType;

    @Column(name = "result_json", nullable = false, columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CanvasOperationEntity() {
    }

    public CanvasOperationEntity(
            long workspaceId,
            String operationId,
            long actorUserId,
            String requestHash,
            long workspaceRevision,
            long eventSeq,
            String operationType,
            String resultJson,
            Instant createdAt) {
        this.workspaceId = workspaceId;
        this.operationId = operationId;
        this.actorUserId = actorUserId;
        this.requestHash = requestHash;
        this.workspaceRevision = workspaceRevision;
        this.eventSeq = eventSeq;
        this.operationType = operationType;
        this.resultJson = resultJson;
        this.createdAt = createdAt;
    }

    public long getWorkspaceId() {
        return workspaceId;
    }

    public String getOperationId() {
        return operationId;
    }

    public long getActorUserId() {
        return actorUserId;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public long getWorkspaceRevision() {
        return workspaceRevision;
    }

    public long getEventSeq() {
        return eventSeq;
    }

    public String getResultJson() {
        return resultJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
