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
@Table(name = "rh_model_alias")
public class ModelAliasEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "legacy_model_id")
    private Long legacyModelId;
    @Column(name = "legacy_model_code", nullable = false, length = 128)
    private String legacyModelCode;
    @Column(name = "model_id", nullable = false)
    private Long modelId;
    @Column(name = "capability_code", length = 96)
    private String capabilityCode;
    @Column(name = "binding_code", length = 96)
    private String bindingCode;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelAliasEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getLegacyModelId() { return legacyModelId; }
    public void setLegacyModelId(Long legacyModelId) { this.legacyModelId = legacyModelId; }
    public String getLegacyModelCode() { return legacyModelCode; }
    public void setLegacyModelCode(String legacyModelCode) { this.legacyModelCode = legacyModelCode; }
    public Long getModelId() { return modelId; }
    public void setModelId(Long modelId) { this.modelId = modelId; }
    public String getCapabilityCode() { return capabilityCode; }
    public void setCapabilityCode(String capabilityCode) { this.capabilityCode = capabilityCode; }
    public String getBindingCode() { return bindingCode; }
    public void setBindingCode(String bindingCode) { this.bindingCode = bindingCode; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
