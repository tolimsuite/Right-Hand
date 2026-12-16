package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_message")
public class AssistantMessageEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(nullable = false)
    private long seq;

    @Column(nullable = false, length = 16)
    private String role;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "client_request_id", nullable = false, length = 128)
    private String clientRequestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AssistantMessageEntity() {
    }

    public AssistantMessageEntity(
            long sessionId,
            long ownerUserId,
            long seq,
            String role,
            String content,
            String clientRequestId,
            Instant createdAt) {
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.seq = seq;
        this.role = role;
        this.content = content;
        this.clientRequestId = clientRequestId;
        this.createdAt = createdAt;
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

    public long getSeq() {
        return seq;
    }

    public String getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public String getClientRequestId() {
        return clientRequestId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
