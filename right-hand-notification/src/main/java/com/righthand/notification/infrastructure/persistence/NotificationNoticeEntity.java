package com.righthand.notification.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_notification_notice")
public class NotificationNoticeEntity {
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String CATEGORY_SYSTEM = "SYSTEM";
    public static final String CATEGORY_ACTIVITY = "ACTIVITY";
    public static final String CATEGORY_UPDATE = "UPDATE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 500)
    private String summary;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, length = 32)
    private String category;

    @Column(nullable = false)
    private boolean pinned;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "view_count", nullable = false)
    private long viewCount;

    @Column(name = "created_by", nullable = false)
    private long createdBy;

    @Column(name = "updated_by", nullable = false)
    private long updatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationNoticeEntity() {
    }

    public NotificationNoticeEntity(
            long createdBy,
            String title,
            String summary,
            String content,
            String category,
            boolean pinned,
            int sortOrder,
            String status,
            Instant startsAt,
            Instant endsAt,
            Instant now) {
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
        this.title = title;
        this.summary = summary;
        this.content = content;
        this.category = category;
        this.pinned = pinned;
        this.sortOrder = sortOrder;
        this.status = status;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.publishedAt = STATUS_PUBLISHED.equals(status) ? now : null;
        this.viewCount = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            String title,
            String summary,
            String content,
            String category,
            boolean pinned,
            int sortOrder,
            String status,
            Instant startsAt,
            Instant endsAt,
            long updatedBy,
            Instant now) {
        this.title = title;
        this.summary = summary;
        this.content = content;
        this.category = category;
        this.pinned = pinned;
        this.sortOrder = sortOrder;
        this.status = status;
        if (STATUS_PUBLISHED.equals(status)) {
            if (this.publishedAt == null) {
                this.publishedAt = now;
            }
        } else {
            this.publishedAt = null;
        }
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.updatedBy = updatedBy;
        this.updatedAt = now;
    }

    public void registerView() {
        this.viewCount = this.viewCount + 1;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public String getContent() {
        return content;
    }

    public String getCategory() {
        return category;
    }

    public boolean isPinned() {
        return pinned;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public String getStatus() {
        return status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public long getViewCount() {
        return viewCount;
    }

    public long getCreatedBy() {
        return createdBy;
    }

    public long getUpdatedBy() {
        return updatedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
