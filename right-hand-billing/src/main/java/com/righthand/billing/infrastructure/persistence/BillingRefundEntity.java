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
@Table(name = "rh_billing_refund")
public class BillingRefundEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "biz_type", nullable = false, length = 32)
    private String bizType;

    @Column(name = "biz_id", nullable = false)
    private long bizId;

    @Column(name = "source_trace_id", nullable = false, length = 64)
    private String sourceTraceId;

    @Column(name = "refund_trace_id", nullable = false, length = 64)
    private String refundTraceId;

    @Column(nullable = false, length = 32)
    private String kind;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 255)
    private String reason;

    @Column(name = "operator_user_id", nullable = false)
    private long operatorUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BillingRefundEntity() {
    }

    public BillingRefundEntity(
            long userId,
            String bizType,
            long bizId,
            String sourceTraceId,
            String refundTraceId,
            String kind,
            BigDecimal amount,
            String reason,
            long operatorUserId,
            Instant createdAt) {
        this.userId = userId;
        this.bizType = bizType;
        this.bizId = bizId;
        this.sourceTraceId = sourceTraceId;
        this.refundTraceId = refundTraceId;
        this.kind = kind;
        this.amount = amount;
        this.reason = reason;
        this.operatorUserId = operatorUserId;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public String getBizType() {
        return bizType;
    }

    public long getBizId() {
        return bizId;
    }

    public String getSourceTraceId() {
        return sourceTraceId;
    }

    public String getRefundTraceId() {
        return refundTraceId;
    }

    public String getKind() {
        return kind;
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

    public Instant getCreatedAt() {
        return createdAt;
    }
}
