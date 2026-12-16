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
@Table(name = "rh_model_channel")
public class ModelChannelEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "name", nullable = false, length = 128)
    private String name;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "model_id", nullable = false)
    private Long modelId;
    @Column(name = "protocol", length = 64)
    private String protocol;
    @Column(name = "priority", nullable = false)
    private Integer priority;
    @Column(name = "weight", nullable = false)
    private Integer weight;
    @Column(name = "enabled", nullable = false)
    private boolean enabled;
    @Column(name = "strategy", nullable = false, length = 24)
    private String strategy;
    @Column(name = "base_url_override", length = 512)
    private String baseUrlOverride;
    @Column(name = "selection_count", nullable = false)
    private Long selectionCount;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelChannelEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public Long getModelId() { return modelId; }
    public void setModelId(Long modelId) { this.modelId = modelId; }
    public String getProtocol() { return protocol; }
    public void setProtocol(String protocol) { this.protocol = protocol; }
    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }
    public Integer getWeight() { return weight; }
    public void setWeight(Integer weight) { this.weight = weight; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getStrategy() { return strategy; }
    public void setStrategy(String strategy) { this.strategy = strategy; }
    public String getBaseUrlOverride() { return baseUrlOverride; }
    public void setBaseUrlOverride(String baseUrlOverride) { this.baseUrlOverride = baseUrlOverride; }
    public Long getSelectionCount() { return selectionCount; }
    public void setSelectionCount(Long selectionCount) { this.selectionCount = selectionCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
