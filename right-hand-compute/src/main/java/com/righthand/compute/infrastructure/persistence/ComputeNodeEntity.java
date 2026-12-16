package com.righthand.compute.infrastructure.persistence;

import com.righthand.compute.domain.ComputeNodeHealthStatus;
import com.righthand.compute.domain.ComputeNodeState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_compute_node")
public class ComputeNodeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, length = 500)
    private String endpoint;

    @Column(name = "pool_code", nullable = false, length = 100)
    private String poolCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ComputeNodeState state;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_status", nullable = false, length = 24)
    private ComputeNodeHealthStatus healthStatus;

    @Column(name = "health_checked_at")
    private Instant healthCheckedAt;

    @Column(name = "worker_id", length = 100)
    private String workerId;

    @Column(name = "security_mode", length = 32)
    private String securityMode;

    @Column(nullable = false, length = 4000)
    private String engines;

    @Column(name = "task_kinds", nullable = false, length = 4000)
    private String taskKinds;

    @Column(name = "max_concurrency", nullable = false)
    private int maxConcurrency;

    @Column(name = "cpu_millis", nullable = false)
    private long cpuMillis;

    @Column(name = "memory_bytes", nullable = false)
    private long memoryBytes;

    @Column(name = "scratch_bytes", nullable = false)
    private long scratchBytes;

    @Column(name = "probe_valid_until")
    private Instant probeValidUntil;

    @Column(name = "created_by_user_id", nullable = false)
    private long createdByUserId;

    @Column(name = "updated_by_user_id", nullable = false)
    private long updatedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected ComputeNodeEntity() {
    }

    public ComputeNodeEntity(
            String name,
            String description,
            String endpoint,
            String poolCode,
            String engines,
            String taskKinds,
            int maxConcurrency,
            long cpuMillis,
            long memoryBytes,
            long scratchBytes,
            long createdByUserId,
            Instant now) {
        this.name = name;
        this.description = description;
        this.endpoint = endpoint;
        this.poolCode = poolCode;
        this.engines = engines;
        this.taskKinds = taskKinds;
        this.maxConcurrency = maxConcurrency;
        this.cpuMillis = cpuMillis;
        this.memoryBytes = memoryBytes;
        this.scratchBytes = scratchBytes;
        this.state = ComputeNodeState.DRAFT;
        this.healthStatus = ComputeNodeHealthStatus.UNCHECKED;
        this.createdByUserId = createdByUserId;
        this.updatedByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void applyConfiguration(
            String name,
            String description,
            String endpoint,
            String poolCode,
            String engines,
            String taskKinds,
            int maxConcurrency,
            long cpuMillis,
            long memoryBytes,
            long scratchBytes,
            long actorUserId,
            Instant now) {
        this.name = name;
        this.description = description;
        this.endpoint = endpoint;
        this.poolCode = poolCode;
        this.engines = engines;
        this.taskKinds = taskKinds;
        this.maxConcurrency = maxConcurrency;
        this.cpuMillis = cpuMillis;
        this.memoryBytes = memoryBytes;
        this.scratchBytes = scratchBytes;
        this.state = ComputeNodeState.DRAFT;
        this.healthStatus = ComputeNodeHealthStatus.UNCHECKED;
        this.healthCheckedAt = null;
        this.workerId = null;
        this.securityMode = null;
        this.probeValidUntil = null;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }

    public void markProbed(
            String workerId,
            String securityMode,
            Instant probeValidUntil,
            long actorUserId,
            Instant now) {
        this.workerId = workerId;
        this.securityMode = securityMode;
        this.probeValidUntil = probeValidUntil;
        this.state = ComputeNodeState.VERIFIED;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }

    public void markActive(long actorUserId, Instant now) {
        this.state = ComputeNodeState.ACTIVE;
        this.healthStatus = ComputeNodeHealthStatus.UNCHECKED;
        this.healthCheckedAt = null;
        this.deactivatedAt = null;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }

    public void markMaintenance(long actorUserId, Instant now) {
        this.state = ComputeNodeState.MAINTENANCE;
        this.healthStatus = ComputeNodeHealthStatus.UNCHECKED;
        this.healthCheckedAt = null;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }

    public void markInactive(long actorUserId, Instant now) {
        this.state = ComputeNodeState.INACTIVE;
        this.healthStatus = ComputeNodeHealthStatus.UNCHECKED;
        this.healthCheckedAt = null;
        this.deactivatedAt = now;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }

    public void markDeleted(long actorUserId, Instant now) {
        this.state = ComputeNodeState.DELETED;
        this.deletedAt = now;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }

    public void recordHealth(ComputeNodeHealthStatus status, Instant checkedAt, long actorUserId, Instant now) {
        this.healthStatus = status;
        this.healthCheckedAt = checkedAt;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getPoolCode() {
        return poolCode;
    }

    public ComputeNodeState getState() {
        return state;
    }

    public ComputeNodeHealthStatus getHealthStatus() {
        return healthStatus;
    }

    public Instant getHealthCheckedAt() {
        return healthCheckedAt;
    }

    public String getWorkerId() {
        return workerId;
    }

    public String getSecurityMode() {
        return securityMode;
    }

    public String getEngines() {
        return engines;
    }

    public String getTaskKinds() {
        return taskKinds;
    }

    public int getMaxConcurrency() {
        return maxConcurrency;
    }

    public long getCpuMillis() {
        return cpuMillis;
    }

    public long getMemoryBytes() {
        return memoryBytes;
    }

    public long getScratchBytes() {
        return scratchBytes;
    }

    public Instant getProbeValidUntil() {
        return probeValidUntil;
    }

    public long getCreatedByUserId() {
        return createdByUserId;
    }

    public long getUpdatedByUserId() {
        return updatedByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeactivatedAt() {
        return deactivatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
