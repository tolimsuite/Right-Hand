package com.righthand.studio.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_studio_generation_job_event")
public class StudioGenerationJobEventEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false)
    private long jobId;

    @Column(nullable = false)
    private long seq;

    @Column(name = "event_type", nullable = false, length = 32)
    private String eventType;

    @Column(name = "job_status", nullable = false, length = 32)
    private String jobStatus;

    @Column(name = "data_json", columnDefinition = "TEXT")
    private String dataJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StudioGenerationJobEventEntity() {
    }

    public StudioGenerationJobEventEntity(
            long jobId,
            long seq,
            String eventType,
            String jobStatus,
            String dataJson,
            Instant createdAt) {
        this.jobId = jobId;
        this.seq = seq;
        this.eventType = eventType;
        this.jobStatus = jobStatus;
        this.dataJson = dataJson;
        this.createdAt = createdAt;
    }

    public long getJobId() {
        return jobId;
    }

    public long getSeq() {
        return seq;
    }

    public String getEventType() {
        return eventType;
    }

    public String getJobStatus() {
        return jobStatus;
    }

    public String getDataJson() {
        return dataJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
