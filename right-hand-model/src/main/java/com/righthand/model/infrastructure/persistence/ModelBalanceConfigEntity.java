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
@Table(name = "rh_model_balance_config")
public class ModelBalanceConfigEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "enabled", nullable = false)
    private boolean enabled;
    @Column(name = "api_enabled", nullable = false)
    private boolean apiEnabled;
    @Column(name = "notification_enabled", nullable = false)
    private boolean notificationEnabled;
    @Column(name = "simulated_enabled", nullable = false)
    private boolean simulatedEnabled;
    @Column(name = "error_rule_enabled", nullable = false)
    private boolean errorRuleEnabled;
    @Column(name = "forecast_enabled", nullable = false)
    private boolean forecastEnabled;
    @Column(name = "currency", nullable = false, length = 16)
    private String currency;
    @Column(name = "warning_threshold", nullable = false, precision = 20, scale = 8)
    private BigDecimal warningThreshold;
    @Column(name = "critical_threshold", nullable = false, precision = 20, scale = 8)
    private BigDecimal criticalThreshold;
    @Column(name = "recovery_threshold", nullable = false, precision = 20, scale = 8)
    private BigDecimal recoveryThreshold;
    @Column(name = "forecast_days", nullable = false)
    private Integer forecastDays;
    @Column(name = "repeat_interval_minutes", nullable = false)
    private Integer repeatIntervalMinutes;
    @Column(name = "query_interval_minutes", nullable = false)
    private Integer queryIntervalMinutes;
    @Column(name = "confirm_count", nullable = false)
    private Integer confirmCount;
    @Column(name = "current_status", nullable = false, length = 16)
    private String currentStatus;
    @Column(name = "current_balance", precision = 20, scale = 8)
    private BigDecimal currentBalance;
    @Column(name = "simulated_balance", precision = 20, scale = 8)
    private BigDecimal simulatedBalance;
    @Column(name = "last_check_time")
    private Instant lastCheckTime;
    @Column(name = "last_success_time")
    private Instant lastSuccessTime;
    @Column(name = "last_error", length = 300)
    private String lastError;
    @Column(name = "silence_until")
    private Instant silenceUntil;
    @Column(name = "consecutive_low", nullable = false)
    private Integer consecutiveLow;
    @Column(name = "updated_by", length = 128)
    private String updatedBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelBalanceConfigEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isApiEnabled() { return apiEnabled; }
    public void setApiEnabled(boolean apiEnabled) { this.apiEnabled = apiEnabled; }
    public boolean isNotificationEnabled() { return notificationEnabled; }
    public void setNotificationEnabled(boolean notificationEnabled) { this.notificationEnabled = notificationEnabled; }
    public boolean isSimulatedEnabled() { return simulatedEnabled; }
    public void setSimulatedEnabled(boolean simulatedEnabled) { this.simulatedEnabled = simulatedEnabled; }
    public boolean isErrorRuleEnabled() { return errorRuleEnabled; }
    public void setErrorRuleEnabled(boolean errorRuleEnabled) { this.errorRuleEnabled = errorRuleEnabled; }
    public boolean isForecastEnabled() { return forecastEnabled; }
    public void setForecastEnabled(boolean forecastEnabled) { this.forecastEnabled = forecastEnabled; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getWarningThreshold() { return warningThreshold; }
    public void setWarningThreshold(BigDecimal warningThreshold) { this.warningThreshold = warningThreshold; }
    public BigDecimal getCriticalThreshold() { return criticalThreshold; }
    public void setCriticalThreshold(BigDecimal criticalThreshold) { this.criticalThreshold = criticalThreshold; }
    public BigDecimal getRecoveryThreshold() { return recoveryThreshold; }
    public void setRecoveryThreshold(BigDecimal recoveryThreshold) { this.recoveryThreshold = recoveryThreshold; }
    public Integer getForecastDays() { return forecastDays; }
    public void setForecastDays(Integer forecastDays) { this.forecastDays = forecastDays; }
    public Integer getRepeatIntervalMinutes() { return repeatIntervalMinutes; }
    public void setRepeatIntervalMinutes(Integer repeatIntervalMinutes) { this.repeatIntervalMinutes = repeatIntervalMinutes; }
    public Integer getQueryIntervalMinutes() { return queryIntervalMinutes; }
    public void setQueryIntervalMinutes(Integer queryIntervalMinutes) { this.queryIntervalMinutes = queryIntervalMinutes; }
    public Integer getConfirmCount() { return confirmCount; }
    public void setConfirmCount(Integer confirmCount) { this.confirmCount = confirmCount; }
    public String getCurrentStatus() { return currentStatus; }
    public void setCurrentStatus(String currentStatus) { this.currentStatus = currentStatus; }
    public BigDecimal getCurrentBalance() { return currentBalance; }
    public void setCurrentBalance(BigDecimal currentBalance) { this.currentBalance = currentBalance; }
    public BigDecimal getSimulatedBalance() { return simulatedBalance; }
    public void setSimulatedBalance(BigDecimal simulatedBalance) { this.simulatedBalance = simulatedBalance; }
    public Instant getLastCheckTime() { return lastCheckTime; }
    public void setLastCheckTime(Instant lastCheckTime) { this.lastCheckTime = lastCheckTime; }
    public Instant getLastSuccessTime() { return lastSuccessTime; }
    public void setLastSuccessTime(Instant lastSuccessTime) { this.lastSuccessTime = lastSuccessTime; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public Instant getSilenceUntil() { return silenceUntil; }
    public void setSilenceUntil(Instant silenceUntil) { this.silenceUntil = silenceUntil; }
    public Integer getConsecutiveLow() { return consecutiveLow; }
    public void setConsecutiveLow(Integer consecutiveLow) { this.consecutiveLow = consecutiveLow; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
