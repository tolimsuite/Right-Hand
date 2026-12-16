package com.righthand.compute.infrastructure.persistence;

import com.righthand.compute.domain.ComputeReservationState;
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
@Table(name = "rh_compute_reservation")
public class ComputeReservationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_key", nullable = false, length = 100)
    private String requestKey;

    @Column(name = "task_key", nullable = false, length = 100)
    private String taskKey;

    @Column(name = "project_key", nullable = false, length = 100)
    private String projectKey;

    @Column(name = "pool_code", nullable = false, length = 100)
    private String poolCode;

    @Column(nullable = false, length = 100)
    private String engine;

    @Column(name = "task_kind", nullable = false, length = 100)
    private String taskKind;

    @Column(name = "cpu_millis", nullable = false)
    private long cpuMillis;

    @Column(name = "memory_bytes", nullable = false)
    private long memoryBytes;

    @Column(name = "scratch_bytes", nullable = false)
    private long scratchBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ComputeReservationState state;

    @Column(name = "node_id")
    private Long nodeId;

    @Column(name = "created_by_user_id", nullable = false)
    private long createdByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected ComputeReservationEntity() {
    }

    public ComputeReservationEntity(
            String requestKey,
            String taskKey,
            String projectKey,
            String poolCode,
            String engine,
            String taskKind,
            long cpuMillis,
            long memoryBytes,
            long scratchBytes,
            long createdByUserId,
            Instant now) {
        this.requestKey = requestKey;
        this.taskKey = taskKey;
        this.projectKey = projectKey;
        this.poolCode = poolCode;
        this.engine = engine;
        this.taskKind = taskKind;
        this.cpuMillis = cpuMillis;
        this.memoryBytes = memoryBytes;
        this.scratchBytes = scratchBytes;
        this.state = ComputeReservationState.PENDING;
        this.createdByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markReserved(long nodeId, Instant now) {
        this.nodeId = nodeId;
        this.state = ComputeReservationState.RESERVED;
        this.updatedAt = now;
    }

    public void markCompleted(Instant now) {
        this.state = ComputeReservationState.COMPLETED;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markCancelled(Instant now) {
        this.state = ComputeReservationState.CANCELLED;
        this.cancelledAt = now;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getRequestKey() { return requestKey; }
    public String getTaskKey() { return taskKey; }
    public String getProjectKey() { return projectKey; }
    public String getPoolCode() { return poolCode; }
    public String getEngine() { return engine; }
    public String getTaskKind() { return taskKind; }
    public long getCpuMillis() { return cpuMillis; }
    public long getMemoryBytes() { return memoryBytes; }
    public long getScratchBytes() { return scratchBytes; }
    public ComputeReservationState getState() { return state; }
    public Long getNodeId() { return nodeId; }
    public long getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
}
