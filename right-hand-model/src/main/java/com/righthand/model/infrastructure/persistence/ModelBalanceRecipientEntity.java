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
@Table(name = "rh_model_balance_recipient")
public class ModelBalanceRecipientEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "recipient_name", nullable = false, length = 64)
    private String recipientName;
    @Column(name = "channel", nullable = false, length = 16)
    private String channel;
    @Column(name = "target_value", nullable = false, length = 255)
    private String targetValue;
    @Column(name = "target_hash", nullable = false, length = 64)
    private String targetHash;
    @Column(name = "display_value", nullable = false, length = 255)
    private String displayValue;
    @Column(name = "enabled", nullable = false)
    private boolean enabled;
    @Column(name = "daily_report_enabled", nullable = false)
    private boolean dailyReportEnabled;
    @Column(name = "provider_ids", length = 1000)
    private String providerIds;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelBalanceRecipientEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRecipientName() { return recipientName; }
    public void setRecipientName(String recipientName) { this.recipientName = recipientName; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getTargetValue() { return targetValue; }
    public void setTargetValue(String targetValue) { this.targetValue = targetValue; }
    public String getTargetHash() { return targetHash; }
    public void setTargetHash(String targetHash) { this.targetHash = targetHash; }
    public String getDisplayValue() { return displayValue; }
    public void setDisplayValue(String displayValue) { this.displayValue = displayValue; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isDailyReportEnabled() { return dailyReportEnabled; }
    public void setDailyReportEnabled(boolean dailyReportEnabled) { this.dailyReportEnabled = dailyReportEnabled; }
    public String getProviderIds() { return providerIds; }
    public void setProviderIds(String providerIds) { this.providerIds = providerIds; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
