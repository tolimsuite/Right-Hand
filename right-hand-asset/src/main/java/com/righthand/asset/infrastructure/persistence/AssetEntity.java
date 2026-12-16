package com.righthand.asset.infrastructure.persistence;

import com.righthand.asset.service.AssetStorageProvider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset")
public class AssetEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(nullable = false, length = 32)
    private String kind;

    @Column(nullable = false, length = 2048)
    private String url;

    @Column(name = "source_task_id")
    private Long sourceTaskId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "storage_key", length = 512)
    private String storageKey;

    @Column(name = "content_type", length = 128)
    private String contentType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Column(length = 64)
    private String sha256;

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_provider", nullable = false, length = 32)
    private AssetStorageProvider storageProvider = AssetStorageProvider.LOCAL;

    @Column(name = "content_purged_at")
    private Instant contentPurgedAt;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "original_file_name", length = 255)
    private String originalFileName;

    @Column(length = 1000)
    private String description;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(nullable = false, length = 32)
    private String source;

    protected AssetEntity() {
    }

    public AssetEntity(long ownerUserId, String kind, String url, Long sourceTaskId, Instant now) {
        this(ownerUserId, kind, url, sourceTaskId, now, AssetStorageProvider.LOCAL);
    }

    public AssetEntity(
            long ownerUserId,
            String kind,
            String url,
            Long sourceTaskId,
            Instant now,
            AssetStorageProvider storageProvider) {
        this(ownerUserId, kind, url, sourceTaskId, now, storageProvider, null, null, null, null, null);
    }

    public AssetEntity(
            long ownerUserId,
            String kind,
            String url,
            Long sourceTaskId,
            Instant now,
            String storageKey,
            String contentType,
            Long sizeBytes,
            String sha256,
            String sourceUrl) {
        this(ownerUserId, kind, url, sourceTaskId, now, AssetStorageProvider.LOCAL, storageKey, contentType,
                sizeBytes, sha256, sourceUrl);
    }

    public AssetEntity(
            long ownerUserId,
            String kind,
            String url,
            Long sourceTaskId,
            Instant now,
            AssetStorageProvider storageProvider,
            String storageKey,
            String contentType,
            Long sizeBytes,
            String sha256,
            String sourceUrl) {
        this.ownerUserId = ownerUserId;
        this.kind = kind;
        this.url = url;
        this.sourceTaskId = sourceTaskId;
        this.createdAt = now;
        this.storageProvider = storageProvider;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.sourceUrl = sourceUrl;
        this.updatedAt = now;
        this.source = sourceTaskId == null ? "UPLOAD" : "GENERATED";
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getKind() {
        return kind;
    }

    public String getUrl() {
        return url;
    }

    public Long getSourceTaskId() {
        return sourceTaskId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public AssetStorageProvider getStorageProvider() {
        return storageProvider;
    }

    public Instant getContentPurgedAt() {
        return contentPurgedAt;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public String getDescription() {
        return description;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getSource() {
        return source;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isContentPurged() {
        return contentPurgedAt != null;
    }

    public void updateMetadata(Long categoryId, String originalFileName, String description, Instant now) {
        this.categoryId = categoryId;
        this.originalFileName = originalFileName;
        this.description = description;
        this.updatedAt = now;
    }

    public void changeKind(String kind, Instant now) {
        this.kind = kind;
        this.updatedAt = now;
    }

    public void assignUrl(String url, Instant now) {
        this.url = url;
        this.updatedAt = now;
    }

    public void markDeleted(Instant deletedAt) {
        this.deletedAt = deletedAt;
        this.updatedAt = deletedAt;
    }

    public void restore() {
        if (isContentPurged()) {
            throw new IllegalStateException("Purged asset content cannot be restored: assetId=" + id);
        }
        this.deletedAt = null;
    }

    public void markContentPurged(Instant purgedAt) {
        if (!isDeleted()) {
            throw new IllegalStateException("Asset content can only be purged after deletion: assetId=" + id);
        }
        this.storageKey = null;
        this.contentType = null;
        this.sizeBytes = null;
        this.sha256 = null;
        this.contentPurgedAt = purgedAt;
        this.updatedAt = purgedAt;
    }
}
