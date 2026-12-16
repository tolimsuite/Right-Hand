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
@Table(name = "rh_model_health_stat")
public class ModelHealthStatEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "bucket_time", nullable = false)
    private Instant bucketTime;
    @Column(name = "provider_code", nullable = false, length = 64)
    private String providerCode;
    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;
    @Column(name = "media_type", length = 20)
    private String mediaType;
    @Column(name = "success_count", nullable = false)
    private Integer successCount;
    @Column(name = "fail_count", nullable = false)
    private Integer failCount;
    @Column(name = "total_latency_ms", nullable = false)
    private Long totalLatencyMs;
    @Column(name = "last_error_message", length = 200)
    private String lastErrorMessage;
    @Column(name = "last_error_time")
    private Instant lastErrorTime;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelHealthStatEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Instant getBucketTime() { return bucketTime; }
    public void setBucketTime(Instant bucketTime) { this.bucketTime = bucketTime; }
    public String getProviderCode() { return providerCode; }
    public void setProviderCode(String providerCode) { this.providerCode = providerCode; }
    public String getModelCode() { return modelCode; }
    public void setModelCode(String modelCode) { this.modelCode = modelCode; }
    public String getMediaType() { return mediaType; }
    public void setMediaType(String mediaType) { this.mediaType = mediaType; }
    public Integer getSuccessCount() { return successCount; }
    public void setSuccessCount(Integer successCount) { this.successCount = successCount; }
    public Integer getFailCount() { return failCount; }
    public void setFailCount(Integer failCount) { this.failCount = failCount; }
    public Long getTotalLatencyMs() { return totalLatencyMs; }
    public void setTotalLatencyMs(Long totalLatencyMs) { this.totalLatencyMs = totalLatencyMs; }
    public String getLastErrorMessage() { return lastErrorMessage; }
    public void setLastErrorMessage(String lastErrorMessage) { this.lastErrorMessage = lastErrorMessage; }
    public Instant getLastErrorTime() { return lastErrorTime; }
    public void setLastErrorTime(Instant lastErrorTime) { this.lastErrorTime = lastErrorTime; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
