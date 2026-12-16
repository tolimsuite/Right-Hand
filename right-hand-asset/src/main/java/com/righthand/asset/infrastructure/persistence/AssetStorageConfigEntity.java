package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_storage_config")
public class AssetStorageConfigEntity {
    @Id
    private Long id;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(name = "local_root", nullable = false, length = 512)
    private String localRoot;

    @Column(name = "remote_base_url", length = 1024)
    private String remoteBaseUrl;

    @Column(name = "remote_token", length = 512)
    private String remoteToken;

    @Column(name = "remote_allowed_hosts", length = 1024)
    private String remoteAllowedHosts;

    @Column(name = "max_upload_bytes", nullable = false)
    private long maxUploadBytes;

    @Column(name = "allowed_content_types", length = 1024)
    private String allowedContentTypes;

    @Column(name = "download_enabled", nullable = false)
    private boolean downloadEnabled;

    @Column(name = "updated_by_user_id", nullable = false)
    private long updatedByUserId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssetStorageConfigEntity() {
    }

    public AssetStorageConfigEntity(
            long id,
            String provider,
            String localRoot,
            String remoteBaseUrl,
            String remoteToken,
            String remoteAllowedHosts,
            long maxUploadBytes,
            String allowedContentTypes,
            boolean downloadEnabled,
            long updatedByUserId,
            Instant now) {
        this.id = id;
        this.provider = provider;
        this.localRoot = localRoot;
        this.remoteBaseUrl = remoteBaseUrl;
        this.remoteToken = remoteToken;
        this.remoteAllowedHosts = remoteAllowedHosts;
        this.maxUploadBytes = maxUploadBytes;
        this.allowedContentTypes = allowedContentTypes;
        this.downloadEnabled = downloadEnabled;
        this.updatedByUserId = updatedByUserId;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getProvider() {
        return provider;
    }

    public String getLocalRoot() {
        return localRoot;
    }

    public String getRemoteBaseUrl() {
        return remoteBaseUrl;
    }

    public String getRemoteToken() {
        return remoteToken;
    }

    public String getRemoteAllowedHosts() {
        return remoteAllowedHosts;
    }

    public long getMaxUploadBytes() {
        return maxUploadBytes;
    }

    public String getAllowedContentTypes() {
        return allowedContentTypes;
    }

    public boolean isDownloadEnabled() {
        return downloadEnabled;
    }

    public long getUpdatedByUserId() {
        return updatedByUserId;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(
            String provider,
            String localRoot,
            String remoteBaseUrl,
            String remoteToken,
            String remoteAllowedHosts,
            long maxUploadBytes,
            String allowedContentTypes,
            boolean downloadEnabled,
            long actorUserId,
            Instant now) {
        this.provider = provider;
        this.localRoot = localRoot;
        this.remoteBaseUrl = remoteBaseUrl;
        this.remoteToken = remoteToken;
        this.remoteAllowedHosts = remoteAllowedHosts;
        this.maxUploadBytes = maxUploadBytes;
        this.allowedContentTypes = allowedContentTypes;
        this.downloadEnabled = downloadEnabled;
        this.updatedByUserId = actorUserId;
        this.updatedAt = now;
    }
}
