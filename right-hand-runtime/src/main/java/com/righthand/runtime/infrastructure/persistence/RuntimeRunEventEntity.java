package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_run_event")
public class RuntimeRunEventEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(nullable = false)
    private long seq;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "payload_json", columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RuntimeRunEventEntity() {
    }

    public RuntimeRunEventEntity(long runId, long seq, String eventType, String payloadJson, Instant now) {
        this.runId = runId;
        this.seq = seq;
        this.eventType = eventType;
        this.payloadJson = payloadJson;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public long getRunId() { return runId; }
    public long getSeq() { return seq; }
    public String getEventType() { return eventType; }
    public String getPayloadJson() { return payloadJson; }
    public Instant getCreatedAt() { return createdAt; }
}
