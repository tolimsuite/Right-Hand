package com.righthand.billing.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_billing_account")
public class BillingAccountEntity {
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "available_balance", nullable = false, precision = 18, scale = 4)
    private BigDecimal availableBalance;

    @Column(name = "frozen_balance", nullable = false, precision = 18, scale = 4)
    private BigDecimal frozenBalance;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BillingAccountEntity() {
    }

    public BillingAccountEntity(long userId, Instant now) {
        this.userId = userId;
        this.availableBalance = BigDecimal.ZERO.setScale(4);
        this.frozenBalance = BigDecimal.ZERO.setScale(4);
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void applyHold(BigDecimal amount, Instant now) {
        this.availableBalance = this.availableBalance.subtract(amount);
        this.frozenBalance = this.frozenBalance.add(amount);
        this.updatedAt = now;
    }

    public void applySettlement(BigDecimal frozenAmount, BigDecimal actualCost, Instant now) {
        this.frozenBalance = this.frozenBalance.subtract(frozenAmount);
        this.availableBalance = this.availableBalance.add(frozenAmount).subtract(actualCost);
        this.updatedAt = now;
    }

    public void applyRefund(BigDecimal amount, Instant now) {
        this.frozenBalance = this.frozenBalance.subtract(amount);
        this.availableBalance = this.availableBalance.add(amount);
        this.updatedAt = now;
    }

    public void applyAdjustment(BigDecimal delta, Instant now) {
        this.availableBalance = this.availableBalance.add(delta);
        this.updatedAt = now;
    }

    public void applySettledRefund(BigDecimal amount, Instant now) {
        this.availableBalance = this.availableBalance.add(amount);
        this.updatedAt = now;
    }

    public long getUserId() {
        return userId;
    }

    public BigDecimal getAvailableBalance() {
        return availableBalance;
    }

    public BigDecimal getFrozenBalance() {
        return frozenBalance;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
