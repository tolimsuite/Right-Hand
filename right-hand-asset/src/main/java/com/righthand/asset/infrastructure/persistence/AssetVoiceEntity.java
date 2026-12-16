package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_voice")
public class AssetVoiceEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "voice_code", nullable = false, length = 128)
    private String voiceCode;

    @Column(name = "voice_name", nullable = false, length = 128)
    private String voiceName;

    @Column(name = "avatar_url", length = 1024)
    private String avatarUrl;

    @Column(name = "sample_url", length = 1024)
    private String sampleUrl;

    @Column(length = 16)
    private String language;

    @Column(length = 16)
    private String gender;

    @Column(name = "age_range", length = 16)
    private String ageRange;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected AssetVoiceEntity() {
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getVoiceCode() {
        return voiceCode;
    }

    public String getVoiceName() {
        return voiceName;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public String getSampleUrl() {
        return sampleUrl;
    }

    public String getLanguage() {
        return language;
    }

    public String getGender() {
        return gender;
    }

    public String getAgeRange() {
        return ageRange;
    }

    public String getDescription() {
        return description;
    }

    public String getStatus() {
        return status;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
