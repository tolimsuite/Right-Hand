package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_artifact_adoption")
public class AssistantArtifactAdoptionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "artifact_id", nullable = false)
    private long artifactId;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(nullable = false, length = 16)
    private String scope;

    @Column(name = "target_kind", nullable = false, length = 40)
    private String targetKind;

    @Column(name = "target_object_id", nullable = false, length = 128)
    private String targetObjectId;

    @Column(name = "client_request_id", nullable = false, length = 128)
    private String clientRequestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AssistantArtifactAdoptionEntity() {
    }

    public AssistantArtifactAdoptionEntity(
            long artifactId,
            long sessionId,
            long ownerUserId,
            String scope,
            String targetKind,
            String targetObjectId,
            String clientRequestId,
            Instant now) {
        this.artifactId = artifactId;
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.scope = scope;
        this.targetKind = targetKind;
        this.targetObjectId = targetObjectId;
        this.clientRequestId = clientRequestId;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getArtifactId() {
        return artifactId;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getScope() {
        return scope;
    }

    public String getTargetKind() {
        return targetKind;
    }

    public String getTargetObjectId() {
        return targetObjectId;
    }

    public String getClientRequestId() {
        return clientRequestId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
