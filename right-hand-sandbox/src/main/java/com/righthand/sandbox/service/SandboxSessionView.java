package com.righthand.sandbox.service;

import com.righthand.sandbox.domain.SandboxProvider;
import com.righthand.sandbox.domain.SandboxSessionState;
import java.time.Instant;

public record SandboxSessionView(
        long id,
        long ownerUserId,
        Long runtimeRunId,
        Long assistantRunId,
        SandboxProvider provider,
        String template,
        String sandboxId,
        SandboxSessionState state,
        Instant expiresAt,
        Instant lastUsedAt,
        Instant createdAt,
        Instant updatedAt,
        String errorCode,
        String errorMessage) {
}
