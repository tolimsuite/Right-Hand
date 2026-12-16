package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_test_grant")
public class RuntimeTestGrantEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "admin_user_id", nullable = false)
    private long adminUserId;

    @Column(name = "member_type", nullable = false, length = 16)
    private String memberType;

    @Column(name = "member_id", nullable = false)
    private long memberId;

    @Column(name = "draft_digest", nullable = false, length = 64)
    private String draftDigest;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "client_request_id", length = 64)
    private String clientRequestId;

    @Column(name = "run_id")
    private Long runId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RuntimeTestGrantEntity() {
    }

    public RuntimeTestGrantEntity(
            long userId, long adminUserId, String memberType, long memberId,
            String draftDigest, Instant expiresAt, Instant now) {
        this.userId = userId;
        this.adminUserId = adminUserId;
        this.memberType = memberType;
        this.memberId = memberId;
        this.draftDigest = draftDigest;
        this.status = "ISSUED";
        this.expiresAt = expiresAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void consume(String clientRequestId, Long runId, Instant now) {
        this.status = "CONSUMED";
        this.clientRequestId = clientRequestId;
        this.runId = runId;
        this.updatedAt = now;
    }

    public void expire(Instant now) {
        this.status = "EXPIRED";
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public long getUserId() { return userId; }
    public long getAdminUserId() { return adminUserId; }
    public String getMemberType() { return memberType; }
    public long getMemberId() { return memberId; }
    public String getDraftDigest() { return draftDigest; }
    public String getStatus() { return status; }
    public String getClientRequestId() { return clientRequestId; }
    public Long getRunId() { return runId; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
