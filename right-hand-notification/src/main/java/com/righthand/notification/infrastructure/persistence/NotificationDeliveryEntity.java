package com.righthand.notification.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_notification_delivery")
public class NotificationDeliveryEntity {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String STATUS_FAILED = "FAILED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notification_id", nullable = false)
    private long notificationId;

    @Column(name = "webhook_id", nullable = false)
    private long webhookId;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "lease_owner", length = 128)
    private String leaseOwner;

    @Column(name = "leased_until")
    private Instant leasedUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationDeliveryEntity() {
    }

    public NotificationDeliveryEntity(long notificationId, long webhookId, Instant createdAt) {
        this.notificationId = notificationId;
        this.webhookId = webhookId;
        this.status = STATUS_PENDING;
        this.attempts = 0;
        this.nextAttemptAt = createdAt;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public void markSucceeded(Instant now) {
        this.status = STATUS_SUCCEEDED;
        this.attempts += 1;
        this.lastError = null;
        this.leaseOwner = null;
        this.leasedUntil = null;
        this.updatedAt = now;
    }

    public void markFailed(String error, Instant now) {
        this.status = STATUS_FAILED;
        this.attempts += 1;
        this.lastError = error;
        this.leaseOwner = null;
        this.leasedUntil = null;
        this.updatedAt = now;
    }

    public void markRetryScheduled(Instant nextAttemptAt, String error, Instant now) {
        this.status = STATUS_PENDING;
        this.attempts += 1;
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = error;
        this.leaseOwner = null;
        this.leasedUntil = null;
        this.updatedAt = now;
    }

    public void claimLease(String leaseOwner, Instant leasedUntil, Instant now) {
        this.leaseOwner = leaseOwner;
        this.leasedUntil = leasedUntil;
        this.updatedAt = now;
    }

    public boolean isLeaseAvailableAt(Instant now) {
        return leaseOwner == null || leasedUntil == null || !leasedUntil.isAfter(now);
    }

    public Long getId() {
        return id;
    }

    public long getNotificationId() {
        return notificationId;
    }

    public long getWebhookId() {
        return webhookId;
    }

    public String getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public String getLastError() {
        return lastError;
    }

    public String getLeaseOwner() {
        return leaseOwner;
    }

    public Instant getLeasedUntil() {
        return leasedUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
