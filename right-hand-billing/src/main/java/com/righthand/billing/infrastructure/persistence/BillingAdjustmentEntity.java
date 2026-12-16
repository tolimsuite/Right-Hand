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
@Table(name = "rh_billing_adjustment")
public class BillingAdjustmentEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(nullable = false, length = 16)
    private String direction;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 255)
    private String reason;

    @Column(name = "operator_user_id", nullable = false)
    private long operatorUserId;

    @Column(name = "idempotency_key", length = 64)
    private String idempotencyKey;

    @Column(name = "available_before", nullable = false, precision = 18, scale = 4)
    private BigDecimal availableBefore;

    @Column(name = "available_after", nullable = false, precision = 18, scale = 4)
    private BigDecimal availableAfter;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BillingAdjustmentEntity() {
    }

    public BillingAdjustmentEntity(
            long userId,
            String traceId,
            String direction,
            BigDecimal amount,
            String reason,
            long operatorUserId,
            String idempotencyKey,
            BigDecimal availableBefore,
            BigDecimal availableAfter,
            Instant createdAt) {
        this.userId = userId;
        this.traceId = traceId;
        this.direction = direction;
        this.amount = amount;
        this.reason = reason;
        this.operatorUserId = operatorUserId;
        this.idempotencyKey = idempotencyKey;
        this.availableBefore = availableBefore;
        this.availableAfter = availableAfter;
        this.createdAt = createdAt;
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

    public String getDirection() {
        return direction;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getReason() {
        return reason;
    }

    public long getOperatorUserId() {
        return operatorUserId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public BigDecimal getAvailableBefore() {
        return availableBefore;
    }

    public BigDecimal getAvailableAfter() {
        return availableAfter;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
