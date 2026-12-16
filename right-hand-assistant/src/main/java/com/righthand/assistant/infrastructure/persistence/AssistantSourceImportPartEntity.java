package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_source_import_part")
public class AssistantSourceImportPartEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "import_id", nullable = false)
    private long importId;

    @Column(name = "part_index", nullable = false)
    private int partIndex;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AssistantSourceImportPartEntity() {
    }

    public AssistantSourceImportPartEntity(long importId, int partIndex, String content, Instant now) {
        this.importId = importId;
        this.partIndex = partIndex;
        this.content = content;
        this.status = "PENDING";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markProcessed(Instant now) {
        this.status = "PROCESSED";
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getImportId() {
        return importId;
    }

    public int getPartIndex() {
        return partIndex;
    }

    public String getContent() {
        return content;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
