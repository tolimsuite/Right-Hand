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
@Table(name = "rh_model")
public class AiModelEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "provider_id", nullable = false)
    private long providerId;

    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;

    @Column(name = "display_name", nullable = false, length = 128)
    private String displayName;

    @Column(nullable = false, length = 32)
    private String capability;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitCost;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "lifecycle_status", nullable = false, length = 24)
    private String lifecycleStatus = "ACTIVE";

    @Column(name = "retired_at")
    private Instant retiredAt;

    @Column(name = "retire_reason", length = 500)
    private String retireReason;

    protected AiModelEntity() {
    }

    public AiModelEntity(
            long providerId,
            String modelCode,
            String displayName,
            String capability,
            BigDecimal unitCost,
            boolean enabled,
            Instant now) {
        this.providerId = providerId;
        this.modelCode = modelCode;
        this.displayName = displayName;
        this.capability = capability;
        this.unitCost = unitCost;
        this.enabled = enabled;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            long providerId,
            String modelCode,
            String displayName,
            String capability,
            BigDecimal unitCost,
            boolean enabled,
            Instant now) {
        this.providerId = providerId;
        this.modelCode = modelCode;
        this.displayName = displayName;
        this.capability = capability;
        this.unitCost = unitCost;
        this.enabled = enabled;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getProviderId() {
        return providerId;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCapability() {
        return capability;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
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

    public String getLifecycleStatus() {
        return lifecycleStatus;
    }

    public Instant getRetiredAt() {
        return retiredAt;
    }

    public String getRetireReason() {
        return retireReason;
    }

    public boolean isRetired() {
        return "RETIRED".equals(lifecycleStatus);
    }

    public void retire(String reason, Instant now) {
        this.lifecycleStatus = "RETIRED";
        this.retiredAt = now;
        this.retireReason = reason;
        this.updatedAt = now;
    }

    public void restore(Instant now) {
        this.lifecycleStatus = "ACTIVE";
        this.retiredAt = null;
        this.retireReason = null;
        this.updatedAt = now;
    }

    public void changeEnabled(boolean enabled, Instant now) {
        this.enabled = enabled;
        this.updatedAt = now;
    }
}
