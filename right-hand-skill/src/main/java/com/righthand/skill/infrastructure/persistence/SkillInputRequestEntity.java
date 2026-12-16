package com.righthand.skill.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_skill_input_request")
public class SkillInputRequestEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private long runId;

    @Column(name = "context_version", nullable = false, length = 64)
    private String contextVersion;

    @Column(name = "schema_digest", nullable = false, length = 64)
    private String schemaDigest;

    @Column(name = "questions_json", nullable = false, columnDefinition = "TEXT")
    private String questionsJson;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    protected SkillInputRequestEntity() {
    }

    public SkillInputRequestEntity(
            long runId, String contextVersion, String schemaDigest, String questionsJson, Instant now) {
        this.runId = runId;
        this.contextVersion = contextVersion;
        this.schemaDigest = schemaDigest;
        this.questionsJson = questionsJson;
        this.status = "PENDING";
        this.createdAt = now;
    }

    public void markResponded(Instant now) {
        this.status = "ANSWERED";
        this.respondedAt = now;
    }

    public Long getId() { return id; }
    public long getRunId() { return runId; }
    public String getContextVersion() { return contextVersion; }
    public String getSchemaDigest() { return schemaDigest; }
    public String getQuestionsJson() { return questionsJson; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRespondedAt() { return respondedAt; }
}
