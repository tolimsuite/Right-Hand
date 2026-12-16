package com.righthand.audit.infrastructure.persistence;

import com.righthand.audit.domain.AuditOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_audit_log")
public class AuditLogEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "http_method", nullable = false, length = 16)
    private String httpMethod;

    @Column(nullable = false, length = 512)
    private String path;

    @Column(nullable = false, length = 32)
    private String action;

    @Column(name = "status_code", nullable = false)
    private int statusCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AuditOutcome outcome;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected AuditLogEntity() {
    }

    public AuditLogEntity(
            String traceId,
            Long actorUserId,
            String httpMethod,
            String path,
            String action,
            int statusCode,
            AuditOutcome outcome,
            long durationMs,
            Instant occurredAt) {
        this.traceId = traceId;
        this.actorUserId = actorUserId;
        this.httpMethod = httpMethod;
        this.path = path;
        this.action = action;
        this.statusCode = statusCode;
        this.outcome = outcome;
        this.durationMs = durationMs;
        this.occurredAt = occurredAt;
    }

    public Long getId() {
        return id;
    }

    public String getTraceId() {
        return traceId;
    }

    public Long getActorUserId() {
        return actorUserId;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public String getPath() {
        return path;
    }

    public String getAction() {
        return action;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public AuditOutcome getOutcome() {
        return outcome;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}