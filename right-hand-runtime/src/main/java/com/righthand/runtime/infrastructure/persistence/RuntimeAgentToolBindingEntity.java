package com.righthand.runtime.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_runtime_agent_tool_binding")
public class RuntimeAgentToolBindingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agent_version_id", nullable = false)
    private long agentVersionId;

    @Column(name = "tool_code", nullable = false, length = 100)
    private String toolCode;

    @Column(name = "contract_version", nullable = false, length = 64)
    private String contractVersion;

    @Column(name = "schema_digest", nullable = false, length = 64)
    private String schemaDigest;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RuntimeAgentToolBindingEntity() {
    }

    public RuntimeAgentToolBindingEntity(
            long agentVersionId, String toolCode, String contractVersion,
            String schemaDigest, Instant now) {
        this.agentVersionId = agentVersionId;
        this.toolCode = toolCode;
        this.contractVersion = contractVersion;
        this.schemaDigest = schemaDigest;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public long getAgentVersionId() { return agentVersionId; }
    public String getToolCode() { return toolCode; }
    public String getContractVersion() { return contractVersion; }
    public String getSchemaDigest() { return schemaDigest; }
    public Instant getCreatedAt() { return createdAt; }
}
