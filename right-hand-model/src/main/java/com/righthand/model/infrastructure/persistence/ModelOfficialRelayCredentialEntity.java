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
@Table(name = "rh_model_official_relay_credential")
public class ModelOfficialRelayCredentialEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "credential_fingerprint", nullable = false, length = 64)
    private String credentialFingerprint;
    @Column(name = "credential_hint", nullable = false, length = 32)
    private String credentialHint;
    @Column(name = "authorized_models_json")
    private String authorizedModelsJson;
    @Column(name = "is_valid", nullable = false)
    private boolean valid;
    @Column(name = "synced_at")
    private Instant syncedAt;
    @Column(name = "updated_by", length = 128)
    private String updatedBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelOfficialRelayCredentialEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public String getCredentialFingerprint() { return credentialFingerprint; }
    public void setCredentialFingerprint(String credentialFingerprint) { this.credentialFingerprint = credentialFingerprint; }
    public String getCredentialHint() { return credentialHint; }
    public void setCredentialHint(String credentialHint) { this.credentialHint = credentialHint; }
    public String getAuthorizedModelsJson() { return authorizedModelsJson; }
    public void setAuthorizedModelsJson(String authorizedModelsJson) { this.authorizedModelsJson = authorizedModelsJson; }
    public boolean isValid() { return valid; }
    public void setValid(boolean valid) { this.valid = valid; }
    public Instant getSyncedAt() { return syncedAt; }
    public void setSyncedAt(Instant syncedAt) { this.syncedAt = syncedAt; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
