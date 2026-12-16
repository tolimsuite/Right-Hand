package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_style_analysis")
public class StyleAnalysisEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "image_url", nullable = false, length = 8192)
    private String imageUrl;

    @Column(name = "request_id", nullable = false, length = 64)
    private String requestId;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StyleAnalysisEntity() {
    }

    public StyleAnalysisEntity(
            long ownerUserId, String imageUrl, String requestId, String status, Instant now) {
        this.ownerUserId = ownerUserId;
        this.imageUrl = imageUrl;
        this.requestId = requestId;
        this.status = status;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public long getOwnerUserId() { return ownerUserId; }
    public String getImageUrl() { return imageUrl; }
    public String getRequestId() { return requestId; }
    public String getStatus() { return status; }
    public String getResultJson() { return resultJson; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
