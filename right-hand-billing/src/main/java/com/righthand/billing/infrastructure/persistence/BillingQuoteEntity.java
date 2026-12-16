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
@Table(name = "rh_billing_quote")
public class BillingQuoteEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "model_id", nullable = false)
    private long modelId;

    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;

    @Column(name = "model_display_name", nullable = false, length = 128)
    private String modelDisplayName;

    @Column(nullable = false, length = 32)
    private String capability;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitCost;

    @Column(nullable = false, precision = 12, scale = 4)
    private BigDecimal multiplier;

    @Column(name = "multiplier_rule_id")
    private Long multiplierRuleId;

    @Column(name = "unit_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "base_amount", nullable = false, precision = 18, scale = 4)
    private BigDecimal baseAmount;

    @Column(name = "multiplier_adjustment", nullable = false, precision = 18, scale = 4)
    private BigDecimal multiplierAdjustment;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal amount;

    @Column(name = "pre_hold_amount", nullable = false, precision = 18, scale = 4)
    private BigDecimal preHoldAmount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BillingQuoteEntity() {
    }

    public BillingQuoteEntity(
            long userId,
            long modelId,
            String modelCode,
            String modelDisplayName,
            String capability,
            int quantity,
            BigDecimal unitCost,
            BigDecimal multiplier,
            Long multiplierRuleId,
            BigDecimal unitPrice,
            BigDecimal baseAmount,
            BigDecimal multiplierAdjustment,
            BigDecimal amount,
            BigDecimal preHoldAmount,
            Instant createdAt) {
        this.userId = userId;
        this.modelId = modelId;
        this.modelCode = modelCode;
        this.modelDisplayName = modelDisplayName;
        this.capability = capability;
        this.quantity = quantity;
        this.unitCost = unitCost;
        this.multiplier = multiplier;
        this.multiplierRuleId = multiplierRuleId;
        this.unitPrice = unitPrice;
        this.baseAmount = baseAmount;
        this.multiplierAdjustment = multiplierAdjustment;
        this.amount = amount;
        this.preHoldAmount = preHoldAmount;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public long getModelId() {
        return modelId;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getModelDisplayName() {
        return modelDisplayName;
    }

    public String getCapability() {
        return capability;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public BigDecimal getMultiplier() {
        return multiplier;
    }

    public Long getMultiplierRuleId() {
        return multiplierRuleId;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getBaseAmount() {
        return baseAmount;
    }

    public BigDecimal getMultiplierAdjustment() {
        return multiplierAdjustment;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getPreHoldAmount() {
        return preHoldAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
