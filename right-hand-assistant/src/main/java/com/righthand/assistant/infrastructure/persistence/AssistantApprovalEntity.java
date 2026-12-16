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
@Table(name = "rh_assistant_approval")
public class AssistantApprovalEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "run_id")
    private Long runId;

    @Column(nullable = false, length = 16)
    private String kind;

    @Column(nullable = false, length = 128)
    private String subject;

    @Column(name = "input_json", nullable = false, columnDefinition = "TEXT")
    private String inputJson;

    @Column(name = "quote_json", nullable = false, columnDefinition = "TEXT")
    private String quoteJson;

    @Column(name = "quoted_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal quotedCost;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false)
    private long revision;

    @Column(name = "client_request_id", nullable = false, length = 128)
    private String clientRequestId;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "decided_by_user_id")
    private Long decidedByUserId;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "effect_status", length = 24)
    private String effectStatus;

    @Column(name = "effect_json", columnDefinition = "TEXT")
    private String effectJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantApprovalEntity() {
    }

    public AssistantApprovalEntity(
            String kind,
            long sessionId,
            long ownerUserId,
            Long runId,
            String subject,
            String inputJson,
            String quoteJson,
            BigDecimal quotedCost,
            String clientRequestId,
            Instant expiresAt,
            Instant now) {
        this.kind = kind;
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.runId = runId;
        this.subject = subject;
        this.inputJson = inputJson;
        this.quoteJson = quoteJson;
        this.quotedCost = quotedCost;
        this.status = "QUOTED";
        this.revision = 1L;
        this.clientRequestId = clientRequestId;
        this.expiresAt = expiresAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markDecided(String newStatus, long userId, Instant now) {
        this.status = newStatus;
        this.decidedByUserId = userId;
        this.decidedAt = now;
        this.revision++;
        this.updatedAt = now;
    }

    public void markExpired(Instant now) {
        this.status = "EXPIRED";
        this.revision++;
        this.updatedAt = now;
    }

    public void markEffectResolved(String newStatus, String newEffectJson, Instant now) {
        this.effectStatus = newStatus;
        this.effectJson = newEffectJson;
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

    public String getKind() {
        return kind;
    }

    public String getSubject() {
        return subject;
    }

    public String getInputJson() {
        return inputJson;
    }

    public String getQuoteJson() {
        return quoteJson;
    }

    public BigDecimal getQuotedCost() {
        return quotedCost;
    }

    public String getStatus() {
        return status;
    }

    public long getRevision() {
        return revision;
    }

    public String getClientRequestId() {
        return clientRequestId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Long getDecidedByUserId() {
        return decidedByUserId;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getEffectStatus() {
        return effectStatus;
    }

    public String getEffectJson() {
        return effectJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
