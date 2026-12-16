package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_tag")
public class AssetTagEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "asset_id", nullable = false)
    private long assetId;

    @Column(nullable = false, length = 64)
    private String tag;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AssetTagEntity() {
    }

    public AssetTagEntity(long assetId, String tag, Instant now) {
        this.assetId = assetId;
        this.tag = tag;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getAssetId() {
        return assetId;
    }

    public String getTag() {
        return tag;
    }
}
