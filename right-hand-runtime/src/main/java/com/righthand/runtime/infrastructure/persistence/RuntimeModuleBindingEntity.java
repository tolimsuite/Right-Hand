package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_module_binding")
public class RuntimeModuleBindingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "module_code", nullable = false, length = 64)
    private String moduleCode;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(name = "agent_version_id")
    private Long agentVersionId;

    @Column(nullable = false)
    private long revision;

    @Column(name = "updated_by_user_id")
    private Long updatedByUserId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RuntimeModuleBindingEntity() {
    }

    public void bind(Long agentId, Long agentVersionId, Long updatedByUserId, Instant now) {
        this.agentId = agentId;
        this.agentVersionId = agentVersionId;
        this.revision = this.revision + 1;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public void clear(Long updatedByUserId, Instant now) {
        this.agentId = null;
        this.agentVersionId = null;
        this.revision = this.revision + 1;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getModuleCode() { return moduleCode; }
    public String getName() { return name; }
    public Long getAgentId() { return agentId; }
    public Long getAgentVersionId() { return agentVersionId; }
    public long getRevision() { return revision; }
    public Long getUpdatedByUserId() { return updatedByUserId; }
    public Instant getUpdatedAt() { return updatedAt; }
}
