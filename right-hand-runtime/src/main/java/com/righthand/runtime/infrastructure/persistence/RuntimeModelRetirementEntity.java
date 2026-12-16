package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_model_retirement")
public class RuntimeModelRetirementEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "model_code", nullable = false, length = 128)
    private String modelCode;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "retired_by_user_id", nullable = false)
    private long retiredByUserId;

    @Column(name = "retired_at", nullable = false)
    private Instant retiredAt;

    protected RuntimeModelRetirementEntity() {
    }

    public RuntimeModelRetirementEntity(
            String modelCode, String reason, long retiredByUserId, Instant retiredAt) {
        this.modelCode = modelCode;
        this.reason = reason;
        this.retiredByUserId = retiredByUserId;
        this.retiredAt = retiredAt;
    }

    public Long getId() { return id; }
    public String getModelCode() { return modelCode; }
    public String getReason() { return reason; }
    public long getRetiredByUserId() { return retiredByUserId; }
    public Instant getRetiredAt() { return retiredAt; }
}
