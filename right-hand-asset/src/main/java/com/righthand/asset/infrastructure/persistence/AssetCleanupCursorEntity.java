package com.righthand.asset.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_asset_cleanup_cursor")
public class AssetCleanupCursorEntity {
    @Id
    @Column(name = "cursor_name", nullable = false, length = 64)
    private String cursorName;

    @Column(name = "next_id", nullable = false)
    private long nextId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssetCleanupCursorEntity() {
    }

    public AssetCleanupCursorEntity(String cursorName, Instant now) {
        this.cursorName = cursorName;
        this.nextId = 0;
        this.updatedAt = now;
    }

    public String getCursorName() {
        return cursorName;
    }

    public long getNextId() {
        return nextId;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void moveTo(long nextId, Instant now) {
        if (nextId < 0) {
            throw new IllegalArgumentException("Asset cleanup cursor next id must not be negative: " + nextId);
        }
        this.nextId = nextId;
        this.updatedAt = now;
    }
}
