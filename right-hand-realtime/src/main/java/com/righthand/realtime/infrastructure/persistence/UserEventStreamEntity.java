package com.righthand.realtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rh_realtime_user_event_stream")
public class UserEventStreamEntity {
    @Id
    @Column(name = "user_id")
    private long userId;

    @Column(name = "last_seq", nullable = false)
    private long lastSeq;

    protected UserEventStreamEntity() {
    }

    public UserEventStreamEntity(long userId) {
        if (userId < 1) {
            throw new IllegalArgumentException("userId must be positive: " + userId);
        }
        this.userId = userId;
    }

    public long allocateSeq() {
        lastSeq = lastSeq + 1;
        return lastSeq;
    }

    public long getUserId() {
        return userId;
    }

    public long getLastSeq() {
        return lastSeq;
    }
}
