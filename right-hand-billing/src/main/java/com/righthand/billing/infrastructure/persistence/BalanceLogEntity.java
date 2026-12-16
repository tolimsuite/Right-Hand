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
@Table(name = "rh_balance_log")
public class BalanceLogEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "change_type", nullable = false, length = 32)
    private String changeType;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal amount;

    @Column(name = "available_before", nullable = false, precision = 18, scale = 4)
    private BigDecimal availableBefore;

    @Column(name = "available_after", nullable = false, precision = 18, scale = 4)
    private BigDecimal availableAfter;

    @Column(name = "frozen_before", nullable = false, precision = 18, scale = 4)
    private BigDecimal frozenBefore;

    @Column(name = "frozen_after", nullable = false, precision = 18, scale = 4)
    private BigDecimal frozenAfter;

    @Column(name = "biz_type", nullable = false, length = 32)
    private String bizType;

    @Column(name = "biz_id", nullable = false)
    private long bizId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(length = 255)
    private String reason;

    @Column(name = "operator_user_id")
    private Long operatorUserId;

    protected BalanceLogEntity() {
    }

    public BalanceLogEntity(
            long userId,
            String traceId,
            String changeType,
            BigDecimal amount,
            BigDecimal availableBefore,
            BigDecimal availableAfter,
            BigDecimal frozenBefore,
            BigDecimal frozenAfter,
            String bizType,
            long bizId,
            Instant createdAt) {
        this(
                userId,
                traceId,
                changeType,
                amount,
                availableBefore,
                availableAfter,
                frozenBefore,
                frozenAfter,
                bizType,
                bizId,
                createdAt,
                null,
                null);
    }

    public BalanceLogEntity(
            long userId,
            String traceId,
            String changeType,
            BigDecimal amount,
            BigDecimal availableBefore,
            BigDecimal availableAfter,
            BigDecimal frozenBefore,
            BigDecimal frozenAfter,
            String bizType,
            long bizId,
            Instant createdAt,
            String reason,
            Long operatorUserId) {
        this.userId = userId;
        this.traceId = traceId;
        this.changeType = changeType;
        this.amount = amount;
        this.availableBefore = availableBefore;
        this.availableAfter = availableAfter;
        this.frozenBefore = frozenBefore;
        this.frozenAfter = frozenAfter;
        this.bizType = bizType;
        this.bizId = bizId;
        this.createdAt = createdAt;
        this.reason = reason;
        this.operatorUserId = operatorUserId;
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public String getTraceId() {
        return traceId;
    }

    public String getChangeType() {
        return changeType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getAvailableBefore() {
        return availableBefore;
    }

    public BigDecimal getAvailableAfter() {
        return availableAfter;
    }

    public BigDecimal getFrozenBefore() {
        return frozenBefore;
    }

    public BigDecimal getFrozenAfter() {
        return frozenAfter;
    }

    public String getBizType() {
        return bizType;
    }

    public long getBizId() {
        return bizId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getReason() {
        return reason;
    }

    public Long getOperatorUserId() {
        return operatorUserId;
    }
}
