package com.righthand.compute.infrastructure.persistence;

import com.righthand.compute.domain.ComputeNodeHealthStatus;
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
@Table(name = "rh_compute_node_health")
public class ComputeNodeHealthRecordEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "node_id", nullable = false)
    private long nodeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ComputeNodeHealthStatus status;

    @Column(length = 500)
    private String message;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    @Column(name = "checked_by_user_id", nullable = false)
    private long checkedByUserId;

    protected ComputeNodeHealthRecordEntity() {
    }

    public ComputeNodeHealthRecordEntity(
            long nodeId,
            ComputeNodeHealthStatus status,
            String message,
            Instant checkedAt,
            long checkedByUserId) {
        this.nodeId = nodeId;
        this.status = status;
        this.message = message;
        this.checkedAt = checkedAt;
        this.checkedByUserId = checkedByUserId;
    }

    public Long getId() { return id; }
    public long getNodeId() { return nodeId; }
    public ComputeNodeHealthStatus getStatus() { return status; }
    public String getMessage() { return message; }
    public Instant getCheckedAt() { return checkedAt; }
    public long getCheckedByUserId() { return checkedByUserId; }
}
