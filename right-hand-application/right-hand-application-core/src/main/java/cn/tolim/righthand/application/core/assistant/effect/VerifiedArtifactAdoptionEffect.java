package cn.tolim.righthand.application.core.assistant.effect;

public record VerifiedArtifactAdoptionEffect(
        Long userId,
        Long sessionId,
        Long projectId,
        Long workspaceId,
        Long artifactId,
        Long adoptionId,
        String clientRequestId,
        String requestDigest,
        String targetKind,
        String targetObjectId,
        String expectedTargetRevision,
        String resultTargetRevision,
        String artifactContentHash,
        String receiptJson) {}
