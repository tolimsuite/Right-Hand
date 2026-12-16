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
@Table(name = "rh_model_user_ai_config")
public class ModelUserAiConfigEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "custom_base_url", length = 500)
    private String customBaseUrl;
    @Column(name = "custom_api_key", length = 500)
    private String customApiKey;
    @Column(name = "custom_api_key_hint", length = 32)
    private String customApiKeyHint;
    @Column(name = "is_enabled", nullable = false)
    private boolean enabled;
    @Column(name = "remark", length = 500)
    private String remark;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelUserAiConfigEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public String getCustomBaseUrl() { return customBaseUrl; }
    public void setCustomBaseUrl(String customBaseUrl) { this.customBaseUrl = customBaseUrl; }
    public String getCustomApiKey() { return customApiKey; }
    public void setCustomApiKey(String customApiKey) { this.customApiKey = customApiKey; }
    public String getCustomApiKeyHint() { return customApiKeyHint; }
    public void setCustomApiKeyHint(String customApiKeyHint) { this.customApiKeyHint = customApiKeyHint; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
