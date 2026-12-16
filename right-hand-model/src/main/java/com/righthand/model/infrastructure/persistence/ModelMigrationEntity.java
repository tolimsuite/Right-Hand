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
@Table(name = "rh_model_migration")
public class ModelMigrationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "request_key", nullable = false, length = 80)
    private String requestKey;
    @Column(name = "request_digest", length = 64)
    private String requestDigest;
    @Column(name = "status", nullable = false, length = 20)
    private String status;
    @Column(name = "affected_models", nullable = false)
    private Integer affectedModels;
    @Column(name = "source_model_id")
    private Long sourceModelId;
    @Column(name = "target_model_id")
    private Long targetModelId;
    @Column(name = "before_json")
    private String beforeJson;
    @Column(name = "after_json")
    private String afterJson;
    @Column(name = "created_by", length = 128)
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelMigrationEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String requestKey) { this.requestKey = requestKey; }
    public String getRequestDigest() { return requestDigest; }
    public void setRequestDigest(String requestDigest) { this.requestDigest = requestDigest; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getAffectedModels() { return affectedModels; }
    public void setAffectedModels(Integer affectedModels) { this.affectedModels = affectedModels; }
    public Long getSourceModelId() { return sourceModelId; }
    public void setSourceModelId(Long sourceModelId) { this.sourceModelId = sourceModelId; }
    public Long getTargetModelId() { return targetModelId; }
    public void setTargetModelId(Long targetModelId) { this.targetModelId = targetModelId; }
    public String getBeforeJson() { return beforeJson; }
    public void setBeforeJson(String beforeJson) { this.beforeJson = beforeJson; }
    public String getAfterJson() { return afterJson; }
    public void setAfterJson(String afterJson) { this.afterJson = afterJson; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
