package com.righthand.studio.infrastructure.persistence;

import com.righthand.studio.service.StudioStage;
import com.righthand.studio.service.StudioWorkStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_studio_episode")
public class StudioEpisodeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "work_id", nullable = false)
    private long workId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "episode_no", nullable = false)
    private int episodeNo;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "current_step", nullable = false, length = 32)
    private String currentStep;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudioEpisodeEntity() {
    }

    public StudioEpisodeEntity(
            long workId, long ownerUserId, int episodeNo, String title, Instant now) {
        this.workId = workId;
        this.ownerUserId = ownerUserId;
        this.episodeNo = episodeNo;
        this.title = title;
        this.currentStep = StudioStage.GLOBAL_SETTING.name();
        this.status = StudioWorkStatus.DRAFT.name();
        this.version = 1;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void advance(StudioStage stage, StudioWorkStatus newStatus, Instant now) {
        this.currentStep = stage.name();
        if (newStatus != null) {
            this.status = newStatus.name();
        }
        touch(now);
    }

    public void touch(Instant now) {
        this.updatedAt = now;
        this.version = this.version + 1;
    }

    public Long getId() {
        return id;
    }

    public long getWorkId() {
        return workId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public int getEpisodeNo() {
        return episodeNo;
    }

    public String getTitle() {
        return title;
    }

    public String getCurrentStep() {
        return currentStep;
    }

    public String getStatus() {
        return status;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
