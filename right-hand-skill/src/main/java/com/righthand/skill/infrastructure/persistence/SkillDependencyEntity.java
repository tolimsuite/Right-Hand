package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_dependency")
public class SkillDependencyEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "skill_version_id", nullable = false)
    private long skillVersionId;

    @Column(name = "child_skill_id", nullable = false)
    private long childSkillId;

    @Column(name = "child_version_id", nullable = false)
    private long childVersionId;

    @Column(name = "relation_key", nullable = false, length = 64)
    private String relationKey;

    @Column(name = "required_flag", nullable = false)
    private boolean requiredFlag;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SkillDependencyEntity() {
    }

    public SkillDependencyEntity(
            long skillVersionId,
            long childSkillId,
            long childVersionId,
            String relationKey,
            boolean requiredFlag,
            Instant now) {
        this.skillVersionId = skillVersionId;
        this.childSkillId = childSkillId;
        this.childVersionId = childVersionId;
        this.relationKey = relationKey;
        this.requiredFlag = requiredFlag;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public long getSkillVersionId() { return skillVersionId; }
    public long getChildSkillId() { return childSkillId; }
    public long getChildVersionId() { return childVersionId; }
    public String getRelationKey() { return relationKey; }
    public boolean isRequiredFlag() { return requiredFlag; }
    public Instant getCreatedAt() { return createdAt; }
}
