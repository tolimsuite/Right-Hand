package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_version")
public class SkillVersionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "skill_id", nullable = false)
    private long skillId;

    @Column(nullable = false, length = 64)
    private String version;

    @Column(name = "manifest_json", nullable = false, columnDefinition = "TEXT")
    private String manifestJson;

    @Column(name = "package_digest", nullable = false, length = 64)
    private String packageDigest;

    @Column(nullable = false)
    private boolean trial;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SkillVersionEntity() {
    }

    public SkillVersionEntity(
            long skillId,
            String version,
            String manifestJson,
            String packageDigest,
            Instant now) {
        this(skillId, version, manifestJson, packageDigest, false, now);
    }

    public SkillVersionEntity(
            long skillId,
            String version,
            String manifestJson,
            String packageDigest,
            boolean trial,
            Instant now) {
        this.skillId = skillId;
        this.version = version;
        this.manifestJson = manifestJson;
        this.packageDigest = packageDigest;
        this.trial = trial;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getSkillId() {
        return skillId;
    }

    public String getVersion() {
        return version;
    }

    public String getManifestJson() {
        return manifestJson;
    }

    public String getPackageDigest() {
        return packageDigest;
    }

    public boolean isTrial() {
        return trial;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
