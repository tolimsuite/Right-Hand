package com.righthand.notification.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_notification_campaign")
public class NotificationCampaignEntity {
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_SCHEDULED = "SCHEDULED";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_WITHDRAWN = "WITHDRAWN";
    public static final String RECIPIENT_ALL = "ALL";
    public static final String RECIPIENT_USERS = "USERS";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 1000)
    private String content;

    @Column(name = "recipient_type", nullable = false, length = 16)
    private String recipientType;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "recipient_count", nullable = false)
    private long recipientCount;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "created_by", nullable = false)
    private long createdBy;

    @Column(name = "updated_by", nullable = false)
    private long updatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(nullable = false)
    private long version;

    protected NotificationCampaignEntity() {
    }

    public NotificationCampaignEntity(
            long createdBy,
            String title,
            String content,
            String recipientType,
            Instant scheduledAt,
            Instant now) {
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
        this.title = title;
        this.content = content;
        this.recipientType = recipientType;
        this.status = STATUS_DRAFT;
        this.recipientCount = 0;
        this.scheduledAt = scheduledAt;
        this.createdAt = now;
        this.updatedAt = now;
        this.version = 1;
    }

    public void updateDraft(
            String title,
            String content,
            String recipientType,
            Instant scheduledAt,
            long updatedBy,
            Instant now) {
        this.title = title;
        this.content = content;
        this.recipientType = recipientType;
        this.scheduledAt = scheduledAt;
        touch(updatedBy, now);
    }

    public void updateRecipientCount(long recipientCount) {
        this.recipientCount = recipientCount;
    }

    public void markScheduled(long updatedBy, Instant now) {
        this.status = STATUS_SCHEDULED;
        touch(updatedBy, now);
    }

    public void markPublished(long recipientCount, long updatedBy, Instant now) {
        this.status = STATUS_PUBLISHED;
        this.recipientCount = recipientCount;
        this.publishedAt = now;
        touch(updatedBy, now);
    }

    public void markWithdrawn(long updatedBy, Instant now) {
        this.status = STATUS_WITHDRAWN;
        this.withdrawnAt = now;
        touch(updatedBy, now);
    }

    public void cancelSchedule(long updatedBy, Instant now) {
        this.status = STATUS_DRAFT;
        this.scheduledAt = null;
        touch(updatedBy, now);
    }

    public void setScheduledAt(Instant scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    private void touch(long updatedBy, Instant now) {
        this.updatedBy = updatedBy;
        this.updatedAt = now;
        this.version = this.version + 1;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public String getRecipientType() {
        return recipientType;
    }

    public String getStatus() {
        return status;
    }

    public long getRecipientCount() {
        return recipientCount;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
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

    public long getVersion() {
        return version;
    }
}
