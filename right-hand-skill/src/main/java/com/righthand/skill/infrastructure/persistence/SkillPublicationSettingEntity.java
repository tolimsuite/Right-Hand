package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_publication_setting")
public class SkillPublicationSettingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "allow_user_public_skills", nullable = false)
    private boolean allowUserPublicSkills;

    @Column(name = "updated_by_user_id")
    private Long updatedByUserId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SkillPublicationSettingEntity() {
    }

    public SkillPublicationSettingEntity(boolean allowUserPublicSkills, Long updatedByUserId, Instant now) {
        this.allowUserPublicSkills = allowUserPublicSkills;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public void update(boolean allowUserPublicSkills, Long updatedByUserId, Instant now) {
        this.allowUserPublicSkills = allowUserPublicSkills;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public boolean isAllowUserPublicSkills() { return allowUserPublicSkills; }
    public Long getUpdatedByUserId() { return updatedByUserId; }
    public Instant getUpdatedAt() { return updatedAt; }
}
