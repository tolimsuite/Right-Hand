package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_source_import")
public class AssistantSourceImportEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Column(name = "client_request_id", nullable = false, length = 128)
    private String clientRequestId;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(name = "content_type", nullable = false, length = 128)
    private String contentType;

    @Column(length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "total_bytes", nullable = false)
    private int totalBytes;

    @Column(name = "total_parts", nullable = false)
    private int totalParts;

    @Column(name = "processed_parts", nullable = false)
    private int processedParts;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false)
    private long revision;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantSourceImportEntity() {
    }

    public AssistantSourceImportEntity(
            long sessionId,
            long ownerUserId,
            String clientRequestId,
            String filename,
            String contentType,
            String title,
            String content,
            int totalBytes,
            int totalParts,
            Instant now) {
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.clientRequestId = clientRequestId;
        this.filename = filename;
        this.contentType = contentType;
        this.title = title;
        this.content = content;
        this.totalBytes = totalBytes;
        this.totalParts = totalParts;
        this.processedParts = 0;
        this.status = "PROCESSING";
        this.revision = 0L;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void advanceTo(int newProcessedParts, Instant now) {
        this.processedParts = newProcessedParts;
        this.revision++;
        this.updatedAt = now;
        if (this.processedParts >= this.totalParts) {
            this.processedParts = this.totalParts;
            this.status = "READY";
            this.completedAt = now;
        }
    }

    public void cancel(Instant now) {
        this.status = "CANCELLED";
        this.revision++;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getOwnerUserId() {
        return ownerUserId;
    }

    public String getClientRequestId() {
        return clientRequestId;
    }

    public String getFilename() {
        return filename;
    }

    public String getContentType() {
        return contentType;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public int getTotalBytes() {
        return totalBytes;
    }

    public int getTotalParts() {
        return totalParts;
    }

    public int getProcessedParts() {
        return processedParts;
    }

    public String getStatus() {
        return status;
    }

    public long getRevision() {
        return revision;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
