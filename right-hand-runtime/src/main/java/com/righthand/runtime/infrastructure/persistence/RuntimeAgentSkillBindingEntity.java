package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_agent_skill_binding")
public class RuntimeAgentSkillBindingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_version_id", nullable = false)
    private long agentVersionId;

    @Column(name = "skill_id", nullable = false)
    private long skillId;

    @Column(name = "skill_version_id", nullable = false)
    private long skillVersionId;

    @Column(name = "skill_code", nullable = false, length = 128)
    private String skillCode;

    @Column(name = "package_digest", nullable = false, length = 64)
    private String packageDigest;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RuntimeAgentSkillBindingEntity() {
    }

    public RuntimeAgentSkillBindingEntity(
            long agentVersionId, long skillId, long skillVersionId,
            String skillCode, String packageDigest, Instant now) {
        this.agentVersionId = agentVersionId;
        this.skillId = skillId;
        this.skillVersionId = skillVersionId;
        this.skillCode = skillCode;
        this.packageDigest = packageDigest;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public long getAgentVersionId() { return agentVersionId; }
    public long getSkillId() { return skillId; }
    public long getSkillVersionId() { return skillVersionId; }
    public String getSkillCode() { return skillCode; }
    public String getPackageDigest() { return packageDigest; }
    public Instant getCreatedAt() { return createdAt; }
}
