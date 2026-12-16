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
@Table(name = "rh_model_tokendance_authorization")
public class ModelTokendanceAuthorizationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "authorization_ref", nullable = false, length = 64)
    private String authorizationRef;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "admin_user_id", nullable = false)
    private Long adminUserId;
    @Column(name = "status", nullable = false, length = 16)
    private String status;
    @Column(name = "credential_version")
    private Integer credentialVersion;
    @Column(name = "failure_code", length = 64)
    private String failureCode;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "exchanged_at")
    private Instant exchangedAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelTokendanceAuthorizationEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getAuthorizationRef() { return authorizationRef; }
    public void setAuthorizationRef(String authorizationRef) { this.authorizationRef = authorizationRef; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public Long getAdminUserId() { return adminUserId; }
    public void setAdminUserId(Long adminUserId) { this.adminUserId = adminUserId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getCredentialVersion() { return credentialVersion; }
    public void setCredentialVersion(Integer credentialVersion) { this.credentialVersion = credentialVersion; }
    public String getFailureCode() { return failureCode; }
    public void setFailureCode(String failureCode) { this.failureCode = failureCode; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getExchangedAt() { return exchangedAt; }
    public void setExchangedAt(Instant exchangedAt) { this.exchangedAt = exchangedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
