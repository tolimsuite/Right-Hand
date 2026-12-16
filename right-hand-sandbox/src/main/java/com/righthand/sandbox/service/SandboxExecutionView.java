package com.righthand.sandbox.service;

import com.righthand.sandbox.domain.SandboxExecutionMode;
import com.righthand.sandbox.domain.SandboxExecutionStatus;
import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record SandboxExecutionView(
        long id,
        long sessionId,
        long ownerUserId,
        SandboxExecutionMode mode,
        String language,
        String input,
        SandboxExecutionStatus status,
        String stdout,
        String stderr,
        List<JsonNode> results,
        JsonNode error,
        Integer exitCode,
        boolean timedOut,
        Integer executionCount,
        long durationMs,
        boolean stdoutTruncated,
        boolean stderrTruncated,
        Instant createdAt) {
    public SandboxExecutionView {
        results = List.copyOf(results);
    }
}
