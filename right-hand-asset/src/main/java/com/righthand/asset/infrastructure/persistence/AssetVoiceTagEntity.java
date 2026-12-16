package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rh_asset_voice_tag")
public class AssetVoiceTagEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "voice_id", nullable = false)
    private long voiceId;

    @Column(name = "tag_type", nullable = false, length = 32)
    private String tagType;

    @Column(name = "tag_code", nullable = false, length = 64)
    private String tagCode;

    @Column(name = "tag_name", nullable = false, length = 128)
    private String tagName;

    protected AssetVoiceTagEntity() {
    }

    public Long getId() {
        return id;
    }

    public long getVoiceId() {
        return voiceId;
    }

    public String getTagType() {
        return tagType;
    }

    public String getTagCode() {
        return tagCode;
    }

    public String getTagName() {
        return tagName;
    }
}
