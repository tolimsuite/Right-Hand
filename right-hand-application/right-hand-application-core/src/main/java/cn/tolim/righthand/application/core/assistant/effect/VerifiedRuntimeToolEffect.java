package cn.tolim.righthand.application.core.assistant.effect;

import java.util.List;

public record VerifiedRuntimeToolEffect(
        Long userId,
        Long sessionId,
        Long runId,
        Long stepId,
        String idempotencyKey,
        String toolCode,
        String contractVersion,
        String schemaDigest,
        String contextManifestJson,
        String argumentsJson,
        String outputJson,
        List<String> outputArtifactRefs,
        String preparedPayloadJson) {
    public VerifiedRuntimeToolEffect(
            Long userId,
            Long sessionId,
            Long runId,
            Long stepId,
            String idempotencyKey,
            String toolCode,
            String contractVersion,
            String schemaDigest,
            String contextManifestJson,
            String argumentsJson,
            String outputJson,
            List<String> outputArtifactRefs) {
        this(
                userId,
                sessionId,
                runId,
                stepId,
                idempotencyKey,
                toolCode,
                contractVersion,
                schemaDigest,
                contextManifestJson,
                argumentsJson,
                outputJson,
                outputArtifactRefs,
                null);
    }
}
