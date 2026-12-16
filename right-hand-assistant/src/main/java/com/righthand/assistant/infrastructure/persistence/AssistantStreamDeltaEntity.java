package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_assistant_stream_delta")
public class AssistantStreamDeltaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(nullable = false)
    private long seq;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String delta;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AssistantStreamDeltaEntity() {
    }

    public AssistantStreamDeltaEntity(long runId, long seq, String delta, Instant createdAt) {
        this.runId = runId;
        this.seq = seq;
        this.delta = delta;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public long getRunId() {
        return runId;
    }

    public long getSeq() {
        return seq;
    }

    public String getDelta() {
        return delta;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
