package com.righthand.sandbox.infrastructure.persistence;

import com.righthand.sandbox.domain.SandboxProvider;
import com.righthand.sandbox.domain.SandboxSessionState;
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
@Table(name = "rh_sandbox_session")
public class SandboxSessionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "runtime_run_id")
    private Long runtimeRunId;

    @Column(name = "assistant_run_id")
    private Long assistantRunId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SandboxProvider provider;

    @Column(nullable = false, length = 200)
    private String template;

    @Column(name = "sandbox_id", length = 200)
    private String sandboxId;

    @Column(name = "envd_access_token", columnDefinition = "TEXT")
    private String envdAccessToken;

    @Column(name = "traffic_access_token", columnDefinition = "TEXT")
    private String trafficAccessToken;

    @Column(length = 255)
    private String domain;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SandboxSessionState state;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    protected SandboxSessionEntity() {
    }

    public SandboxSessionEntity(
            long ownerUserId,
            Long runtimeRunId,
            SandboxProvider provider,
            String template,
            Instant createdAt,
            Instant expiresAt) {
        this(ownerUserId, runtimeRunId, null, provider, template, createdAt, expiresAt);
    }

    public SandboxSessionEntity(
            long ownerUserId,
            Long runtimeRunId,
            Long assistantRunId,
            SandboxProvider provider,
            String template,
            Instant createdAt,
            Instant expiresAt) {
        this.ownerUserId = ownerUserId;
        this.runtimeRunId = runtimeRunId;
        this.assistantRunId = assistantRunId;
        this.provider = provider;
        this.template = template;
        this.state = SandboxSessionState.CREATING;
        this.expiresAt = expiresAt;
        this.lastUsedAt = createdAt;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public void markActive(
            String sandboxId,
            String envdAccessToken,
            String trafficAccessToken,
            String domain,
            Instant expiresAt,
            Instant now) {
        this.sandboxId = sandboxId;
        this.envdAccessToken = envdAccessToken;
        this.trafficAccessToken = trafficAccessToken;
        this.domain = domain;
        this.state = SandboxSessionState.ACTIVE;
        this.expiresAt = expiresAt;
        this.lastUsedAt = now;
        this.updatedAt = now;
        this.errorCode = null;
        this.errorMessage = null;
    }

    public void markResumed(
            String envdAccessToken,
            String trafficAccessToken,
            String domain,
            Instant expiresAt,
            Instant now) {
        if (envdAccessToken != null) {
            this.envdAccessToken = envdAccessToken;
        }
        if (trafficAccessToken != null) {
            this.trafficAccessToken = trafficAccessToken;
        }
        if (domain != null) {
            this.domain = domain;
        }
        this.state = SandboxSessionState.ACTIVE;
        this.expiresAt = expiresAt;
        this.lastUsedAt = now;
        this.updatedAt = now;
        this.errorCode = null;
        this.errorMessage = null;
    }

    public void markPaused(Instant now) {
        this.state = SandboxSessionState.PAUSED;
        this.lastUsedAt = now;
        this.updatedAt = now;
    }

    public void applyTimeout(Instant newExpiresAt, Instant now) {
        this.expiresAt = newExpiresAt;
        this.lastUsedAt = now;
        this.updatedAt = now;
    }

    public void markStopped(Instant now) {
        this.state = SandboxSessionState.STOPPED;
        this.lastUsedAt = now;
        this.updatedAt = now;
    }

    public void markFailed(String errorCode, String errorMessage, Instant now) {
        this.state = SandboxSessionState.FAILED;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.updatedAt = now;
    }

    public void touch(Instant now) {
        this.lastUsedAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public Long getRuntimeRunId() {
        return runtimeRunId;
    }

    public Long getAssistantRunId() {
        return assistantRunId;
    }

    public SandboxProvider getProvider() {
        return provider;
    }

    public String getTemplate() {
        return template;
    }

    public String getSandboxId() {
        return sandboxId;
    }

    public String getEnvdAccessToken() {
        return envdAccessToken;
    }

    public String getTrafficAccessToken() {
        return trafficAccessToken;
    }

    public String getDomain() {
        return domain;
    }

    public SandboxSessionState getState() {
        return state;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
