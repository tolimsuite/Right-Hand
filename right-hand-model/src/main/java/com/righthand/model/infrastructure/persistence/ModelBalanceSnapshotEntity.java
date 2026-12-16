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
@Table(name = "rh_model_balance_snapshot")
public class ModelBalanceSnapshotEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "source_type", nullable = false, length = 16)
    private String sourceType;
    @Column(name = "balance", precision = 20, scale = 8)
    private BigDecimal balance;
    @Column(name = "currency", length = 16)
    private String currency;
    @Column(name = "status", nullable = false, length = 16)
    private String status;
    @Column(name = "precision_type", length = 16)
    private String precisionType;
    @Column(name = "detail_json")
    private String detailJson;
    @Column(name = "error_message", length = 300)
    private String errorMessage;
    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ModelBalanceSnapshotEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public BigDecimal getBalance() { return balance; }
    public void setBalance(BigDecimal balance) { this.balance = balance; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPrecisionType() { return precisionType; }
    public void setPrecisionType(String precisionType) { this.precisionType = precisionType; }
    public String getDetailJson() { return detailJson; }
    public void setDetailJson(String detailJson) { this.detailJson = detailJson; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getCheckedAt() { return checkedAt; }
    public void setCheckedAt(Instant checkedAt) { this.checkedAt = checkedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
