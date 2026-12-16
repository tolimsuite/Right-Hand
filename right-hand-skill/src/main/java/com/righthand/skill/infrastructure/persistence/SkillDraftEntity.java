package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_draft")
public class SkillDraftEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "skill_id", nullable = false)
    private long skillId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "base_version_id")
    private Long baseVersionId;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @Column(nullable = false, length = 64)
    private String digest;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SkillDraftEntity() {
    }

    public SkillDraftEntity(
            long skillId,
            long ownerUserId,
            Long baseVersionId,
            String payloadJson,
            String digest,
            Instant now) {
        this.skillId = skillId;
        this.ownerUserId = ownerUserId;
        this.baseVersionId = baseVersionId;
        this.payloadJson = payloadJson;
        this.digest = digest;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updatePayload(Long baseVersionId, String payloadJson, String digest, Instant now) {
        this.baseVersionId = baseVersionId;
        this.payloadJson = payloadJson;
        this.digest = digest;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public long getSkillId() { return skillId; }
    public long getOwnerUserId() { return ownerUserId; }
    public Long getBaseVersionId() { return baseVersionId; }
    public String getPayloadJson() { return payloadJson; }
    public String getDigest() { return digest; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
