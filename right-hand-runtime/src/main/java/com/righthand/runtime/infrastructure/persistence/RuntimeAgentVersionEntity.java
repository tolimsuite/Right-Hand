package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_agent_version")
public class RuntimeAgentVersionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_id", nullable = false)
    private long agentId;

    @Column(nullable = false, length = 64)
    private String version;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "package_digest", nullable = false, length = 64)
    private String packageDigest;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RuntimeAgentVersionEntity() {
    }

    public RuntimeAgentVersionEntity(
            long agentId, String version, String payloadJson, String packageDigest, Instant now) {
        this.agentId = agentId;
        this.version = version;
        this.payloadJson = payloadJson;
        this.packageDigest = packageDigest;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public long getAgentId() { return agentId; }
    public String getVersion() { return version; }
    public String getPayloadJson() { return payloadJson; }
    public String getPackageDigest() { return packageDigest; }
    public Instant getCreatedAt() { return createdAt; }
}
