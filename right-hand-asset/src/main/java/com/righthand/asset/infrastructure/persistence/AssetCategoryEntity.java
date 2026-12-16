package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_category")
public class AssetCategoryEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "category_type", nullable = false, length = 16)
    private String categoryType;

    @Column(nullable = false, length = 64)
    private String code;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssetCategoryEntity() {
    }

    public AssetCategoryEntity(
            long ownerUserId,
            Long parentId,
            String categoryType,
            String code,
            String name,
            int sortOrder,
            Instant now) {
        this.ownerUserId = ownerUserId;
        this.parentId = parentId;
        this.categoryType = categoryType;
        this.code = code;
        this.name = name;
        this.sortOrder = sortOrder;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public Long getParentId() {
        return parentId;
    }

    public String getCategoryType() {
        return categoryType;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void rename(String name, Instant now) {
        this.name = name;
        this.updatedAt = now;
    }

    public void changeCode(String code, Instant now) {
        this.code = code;
        this.updatedAt = now;
    }

    public void moveTo(Long parentId, Instant now) {
        this.parentId = parentId;
        this.updatedAt = now;
    }

    public void reorder(int sortOrder, Instant now) {
        this.sortOrder = sortOrder;
        this.updatedAt = now;
    }
}
