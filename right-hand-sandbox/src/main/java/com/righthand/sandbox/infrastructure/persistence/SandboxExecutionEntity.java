package com.righthand.sandbox.infrastructure.persistence;

import com.righthand.sandbox.domain.SandboxExecutionMode;
import com.righthand.sandbox.domain.SandboxExecutionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_sandbox_execution")
public class SandboxExecutionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private long sessionId;

    @Column(name = "owner_user_id", nullable = false)
    private long ownerUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SandboxExecutionMode mode;

    @Column(length = 64)
    private String language;

    @Column(name = "input_text", nullable = false, columnDefinition = "TEXT")
    private String inputText;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SandboxExecutionStatus status;

    @Column(columnDefinition = "TEXT")
    private String stdout;

    @Column(columnDefinition = "TEXT")
    private String stderr;

    @Column(name = "result_json", columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "exit_code")
    private Integer exitCode;

    @Column(name = "error_json", columnDefinition = "TEXT")
    private String errorJson;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "timed_out", nullable = false)
    private boolean timedOut;

    @Column(name = "stdout_truncated", nullable = false)
    private boolean stdoutTruncated;

    @Column(name = "stderr_truncated", nullable = false)
    private boolean stderrTruncated;

    @Column(name = "execution_count")
    private Integer executionCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SandboxExecutionEntity() {
    }

    public SandboxExecutionEntity(
            long sessionId,
            long ownerUserId,
            SandboxExecutionMode mode,
            String language,
            String inputText,
            SandboxExecutionStatus status,
            String stdout,
            String stderr,
            String resultJson,
            Integer exitCode,
            String errorJson,
            long durationMs,
            boolean timedOut,
            boolean stdoutTruncated,
            boolean stderrTruncated,
            Integer executionCount,
            Instant createdAt) {
        this.sessionId = sessionId;
        this.ownerUserId = ownerUserId;
        this.mode = mode;
        this.language = language;
        this.inputText = inputText;
        this.status = status;
        this.stdout = stdout;
        this.stderr = stderr;
        this.resultJson = resultJson;
        this.exitCode = exitCode;
        this.errorJson = errorJson;
        this.durationMs = durationMs;
        this.timedOut = timedOut;
        this.stdoutTruncated = stdoutTruncated;
        this.stderrTruncated = stderrTruncated;
        this.executionCount = executionCount;
        this.createdAt = createdAt;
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

    public SandboxExecutionMode getMode() {
        return mode;
    }

    public String getLanguage() {
        return language;
    }

    public String getInputText() {
        return inputText;
    }

    public SandboxExecutionStatus getStatus() {
        return status;
    }

    public String getStdout() {
        return stdout;
    }

    public String getStderr() {
        return stderr;
    }

    public String getResultJson() {
        return resultJson;
    }

    public Integer getExitCode() {
        return exitCode;
    }

    public String getErrorJson() {
        return errorJson;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public boolean isTimedOut() {
        return timedOut;
    }

    public boolean isStdoutTruncated() {
        return stdoutTruncated;
    }

    public boolean isStderrTruncated() {
        return stderrTruncated;
    }

    public Integer getExecutionCount() {
        return executionCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
