package com.righthand.compute.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_compute_scene_assistant_setting")
public class SceneAssistantSettingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "setting_scope", nullable = false, length = 16)
    private String settingScope;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "pool_code", length = 100)
    private String poolCode;

    @Column(name = "updated_by_user_id", nullable = false)
    private long updatedByUserId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SceneAssistantSettingEntity() {
    }

    public SceneAssistantSettingEntity(
            String settingScope, boolean enabled, String poolCode, long updatedByUserId, Instant updatedAt) {
        this.settingScope = settingScope;
        this.enabled = enabled;
        this.poolCode = poolCode;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = updatedAt;
    }

    public void update(boolean enabled, String poolCode, long updatedByUserId, Instant updatedAt) {
        this.enabled = enabled;
        this.poolCode = poolCode;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public String getSettingScope() { return settingScope; }
    public boolean isEnabled() { return enabled; }
    public String getPoolCode() { return poolCode; }
    public long getUpdatedByUserId() { return updatedByUserId; }
    public Instant getUpdatedAt() { return updatedAt; }
}
