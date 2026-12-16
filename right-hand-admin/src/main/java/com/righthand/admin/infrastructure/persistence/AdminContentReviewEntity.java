package com.righthand.admin.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_admin_content_review")
public class AdminContentReviewEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "target_type", nullable = false, length = 32)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private long targetId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(length = 1000)
    private String note;

    @Column(name = "decision_note", length = 1000)
    private String decisionNote;

    @Column(name = "reviewer_user_id")
    private Long reviewerUserId;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdminContentReviewEntity() {
    }

    public AdminContentReviewEntity(
            String targetType, long targetId, long ownerUserId, String note, Instant now) {
        this.targetType = targetType;
        this.targetId = targetId;
        this.ownerUserId = ownerUserId;
        this.status = "PENDING";
        this.note = note;
        this.submittedAt = now;
        this.updatedAt = now;
    }

    public void decide(String status, String decisionNote, long reviewerUserId, Instant now) {
        this.status = status;
        this.decisionNote = decisionNote;
        this.reviewerUserId = reviewerUserId;
        this.reviewedAt = now;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getTargetType() { return targetType; }
    public long getTargetId() { return targetId; }
    public long getOwnerUserId() { return ownerUserId; }
    public String getStatus() { return status; }
    public String getNote() { return note; }
    public String getDecisionNote() { return decisionNote; }
    public Long getReviewerUserId() { return reviewerUserId; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
