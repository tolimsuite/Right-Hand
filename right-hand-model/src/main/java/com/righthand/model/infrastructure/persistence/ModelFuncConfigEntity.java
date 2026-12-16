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
@Table(name = "rh_model_func_config")
public class ModelFuncConfigEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "func_name", nullable = false, length = 100)
    private String funcName;
    @Column(name = "func_code", nullable = false, length = 100)
    private String funcCode;
    @Column(name = "model_type", length = 32)
    private String modelType;
    @Column(name = "generate_mode", length = 32)
    private String generateMode;
    @Column(name = "model_ids_json", nullable = false)
    private String modelIdsJson;
    @Column(name = "status", nullable = false, length = 16)
    private String status;
    @Column(name = "remark", length = 500)
    private String remark;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelFuncConfigEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFuncName() { return funcName; }
    public void setFuncName(String funcName) { this.funcName = funcName; }
    public String getFuncCode() { return funcCode; }
    public void setFuncCode(String funcCode) { this.funcCode = funcCode; }
    public String getModelType() { return modelType; }
    public void setModelType(String modelType) { this.modelType = modelType; }
    public String getGenerateMode() { return generateMode; }
    public void setGenerateMode(String generateMode) { this.generateMode = generateMode; }
    public String getModelIdsJson() { return modelIdsJson; }
    public void setModelIdsJson(String modelIdsJson) { this.modelIdsJson = modelIdsJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
