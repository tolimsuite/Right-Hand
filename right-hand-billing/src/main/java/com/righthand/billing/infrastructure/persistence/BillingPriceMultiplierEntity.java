package com.righthand.billing.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_billing_price_multiplier")
public class BillingPriceMultiplierEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scope_type", nullable = false, length = 16)
    private String scopeType;

    @Column(name = "scope_value", nullable = false, length = 128)
    private String scopeValue;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal multiplier;

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom;

    @Column(name = "effective_to")
    private Instant effectiveTo;

    @Column(nullable = false)
    private int priority;

    @Column(nullable = false)
    private boolean enabled;

    @Column(length = 255)
    private String description;

    @Column(name = "created_by", nullable = false)
    private long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BillingPriceMultiplierEntity() {
    }

    public BillingPriceMultiplierEntity(
            String scopeType,
            String scopeValue,
            BigDecimal multiplier,
            Instant effectiveFrom,
            Instant effectiveTo,
            int priority,
            boolean enabled,
            String description,
            long createdBy,
            Instant now) {
        this.scopeType = scopeType;
        this.scopeValue = scopeValue;
        this.multiplier = multiplier;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
        this.priority = priority;
        this.enabled = enabled;
        this.description = description;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            String scopeType,
            String scopeValue,
            BigDecimal multiplier,
            Instant effectiveFrom,
            Instant effectiveTo,
            int priority,
            boolean enabled,
            String description,
            Instant now) {
        this.scopeType = scopeType;
        this.scopeValue = scopeValue;
        this.multiplier = multiplier;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
        this.priority = priority;
        this.enabled = enabled;
        this.description = description;
        this.updatedAt = now;
    }

    public boolean isEffectiveAt(Instant at) {
        return enabled && !at.isBefore(effectiveFrom) && (effectiveTo == null || at.isBefore(effectiveTo));
    }

    public Long getId() {
        return id;
    }

    public String getScopeType() {
        return scopeType;
    }

    public String getScopeValue() {
        return scopeValue;
    }

    public BigDecimal getMultiplier() {
        return multiplier;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }

    public Instant getEffectiveTo() {
        return effectiveTo;
    }

    public int getPriority() {
        return priority;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getDescription() {
        return description;
    }

    public long getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
