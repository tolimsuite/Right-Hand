package com.righthand.compute.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_compute_scene_assistant_user_setting")
public class SceneAssistantUserSettingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SceneAssistantUserSettingEntity() {
    }

    public SceneAssistantUserSettingEntity(long userId, boolean enabled, Instant updatedAt) {
        this.userId = userId;
        this.enabled = enabled;
        this.updatedAt = updatedAt;
    }

    public void update(boolean enabled, Instant updatedAt) {
        this.enabled = enabled;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public long getUserId() { return userId; }
    public boolean isEnabled() { return enabled; }
    public Instant getUpdatedAt() { return updatedAt; }
}
