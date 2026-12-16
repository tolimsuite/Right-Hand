package com.righthand.model.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_model_provider")
public class ModelProviderEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String code;

    @Column(name = "display_name", nullable = false, length = 128)
    private String displayName;

    @Column(nullable = false, length = 64)
    private String protocol;

    @Column(name = "base_url", nullable = false, length = 512)
    private String baseUrl;

    @Column(name = "api_key_env", length = 128)
    private String apiKeyEnv;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ModelProviderEntity() {
    }

    public ModelProviderEntity(
            String code,
            String displayName,
            String protocol,
            String baseUrl,
            String apiKeyEnv,
            boolean enabled,
            Instant now) {
        this.code = code;
        this.displayName = displayName;
        this.protocol = protocol;
        this.baseUrl = baseUrl;
        this.apiKeyEnv = apiKeyEnv;
        this.enabled = enabled;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            String code,
            String displayName,
            String protocol,
            String baseUrl,
            String apiKeyEnv,
            boolean enabled,
            Instant now) {
        this.code = code;
        this.displayName = displayName;
        this.protocol = protocol;
        this.baseUrl = baseUrl;
        this.apiKeyEnv = apiKeyEnv;
        this.enabled = enabled;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getProtocol() {
        return protocol;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getApiKeyEnv() {
        return apiKeyEnv;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
