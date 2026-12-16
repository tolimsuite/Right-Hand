package com.righthand.model.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_model_tokendance_credential")
public class ModelTokendanceCredentialEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "credential_version", nullable = false)
    private Integer credentialVersion;
    @Column(name = "admin_user_id", nullable = false)
    private Long adminUserId;
    @Column(name = "credential_value", nullable = false)
    private String credentialValue;
    @Column(name = "credential_fingerprint", nullable = false, length = 64)
    private String credentialFingerprint;
    @Column(name = "credential_hint", nullable = false, length = 16)
    private String credentialHint;
    @Column(name = "source_type", nullable = false, length = 16)
    private String sourceType;
    @Column(name = "status", nullable = false, length = 16)
    private String status;
    @Column(name = "authorized_at", nullable = false)
    private Instant authorizedAt;
    @Column(name = "retired_at")
    private Instant retiredAt;
    @Column(name = "revoked_at")
    private Instant revokedAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelTokendanceCredentialEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public Integer getCredentialVersion() { return credentialVersion; }
    public void setCredentialVersion(Integer credentialVersion) { this.credentialVersion = credentialVersion; }
    public Long getAdminUserId() { return adminUserId; }
    public void setAdminUserId(Long adminUserId) { this.adminUserId = adminUserId; }
    public String getCredentialValue() { return credentialValue; }
    public void setCredentialValue(String credentialValue) { this.credentialValue = credentialValue; }
    public String getCredentialFingerprint() { return credentialFingerprint; }
    public void setCredentialFingerprint(String credentialFingerprint) { this.credentialFingerprint = credentialFingerprint; }
    public String getCredentialHint() { return credentialHint; }
    public void setCredentialHint(String credentialHint) { this.credentialHint = credentialHint; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getAuthorizedAt() { return authorizedAt; }
    public void setAuthorizedAt(Instant authorizedAt) { this.authorizedAt = authorizedAt; }
    public Instant getRetiredAt() { return retiredAt; }
    public void setRetiredAt(Instant retiredAt) { this.retiredAt = retiredAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
