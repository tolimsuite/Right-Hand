package com.righthand.compute.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_compute_queue")
public class ComputeQueueEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private long reservationId;

    @Column(name = "pool_code", nullable = false, length = 100)
    private String poolCode;

    @Column(nullable = false, length = 100)
    private String engine;

    @Column(name = "task_kind", nullable = false, length = 100)
    private String taskKind;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ComputeQueueEntity() {
    }

    public ComputeQueueEntity(long reservationId, String poolCode, String engine, String taskKind, Instant createdAt) {
        this.reservationId = reservationId;
        this.poolCode = poolCode;
        this.engine = engine;
        this.taskKind = taskKind;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public long getReservationId() { return reservationId; }
    public String getPoolCode() { return poolCode; }
    public String getEngine() { return engine; }
    public String getTaskKind() { return taskKind; }
    public Instant getCreatedAt() { return createdAt; }
}
