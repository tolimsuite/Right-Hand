package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_budget")
public class AssistantBudgetEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "max_total_cost", precision = 18, scale = 4)
    private BigDecimal maxTotalCost;

    @Column(name = "max_run_cost", precision = 18, scale = 4)
    private BigDecimal maxRunCost;

    @Column(nullable = false)
    private long revision;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantBudgetEntity() {
    }

    public AssistantBudgetEntity(
            long sessionId,
            long ownerUserId,
            BigDecimal maxTotalCost,
            BigDecimal maxRunCost,
            Instant now) {
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.maxTotalCost = maxTotalCost;
        this.maxRunCost = maxRunCost;
        this.revision = 1L;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void revise(BigDecimal newMaxTotalCost, BigDecimal newMaxRunCost, Instant now) {
        this.maxTotalCost = newMaxTotalCost;
        this.maxRunCost = newMaxRunCost;
        this.revision++;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public BigDecimal getMaxTotalCost() {
        return maxTotalCost;
    }

    public BigDecimal getMaxRunCost() {
        return maxRunCost;
    }

    public long getRevision() {
        return revision;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
