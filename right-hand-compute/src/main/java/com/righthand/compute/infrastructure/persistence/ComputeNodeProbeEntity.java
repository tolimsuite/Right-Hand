package com.righthand.compute.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_compute_node_probe")
public class ComputeNodeProbeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "node_id", nullable = false)
    private long nodeId;

    @Column(name = "worker_id", nullable = false, length = 100)
    private String workerId;

    @Column(name = "security_mode", nullable = false, length = 32)
    private String securityMode;

    @Column(nullable = false, length = 4000)
    private String engines;

    @Column(name = "task_kinds", nullable = false, length = 4000)
    private String taskKinds;

    @Column(name = "cpu_millis", nullable = false)
    private long cpuMillis;

    @Column(name = "memory_bytes", nullable = false)
    private long memoryBytes;

    @Column(name = "scratch_bytes", nullable = false)
    private long scratchBytes;

    @Column(name = "max_concurrency", nullable = false)
    private int maxConcurrency;

    @Column(name = "active_jobs", nullable = false)
    private int activeJobs;

    @Column(length = 500)
    private String message;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    @Column(name = "checked_by_user_id", nullable = false)
    private long checkedByUserId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected ComputeNodeProbeEntity() {
    }

    public ComputeNodeProbeEntity(
            long nodeId,
            String workerId,
            String securityMode,
            String engines,
            String taskKinds,
            long cpuMillis,
            long memoryBytes,
            long scratchBytes,
            int maxConcurrency,
            int activeJobs,
            String message,
            Instant checkedAt,
            long checkedByUserId,
            Instant expiresAt) {
        this.nodeId = nodeId;
        this.workerId = workerId;
        this.securityMode = securityMode;
        this.engines = engines;
        this.taskKinds = taskKinds;
        this.cpuMillis = cpuMillis;
        this.memoryBytes = memoryBytes;
        this.scratchBytes = scratchBytes;
        this.maxConcurrency = maxConcurrency;
        this.activeJobs = activeJobs;
        this.message = message;
        this.checkedAt = checkedAt;
        this.checkedByUserId = checkedByUserId;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public long getNodeId() { return nodeId; }
    public String getWorkerId() { return workerId; }
    public String getSecurityMode() { return securityMode; }
    public String getEngines() { return engines; }
    public String getTaskKinds() { return taskKinds; }
    public long getCpuMillis() { return cpuMillis; }
    public long getMemoryBytes() { return memoryBytes; }
    public long getScratchBytes() { return scratchBytes; }
    public int getMaxConcurrency() { return maxConcurrency; }
    public int getActiveJobs() { return activeJobs; }
    public String getMessage() { return message; }
    public Instant getCheckedAt() { return checkedAt; }
    public long getCheckedByUserId() { return checkedByUserId; }
    public Instant getExpiresAt() { return expiresAt; }
}
