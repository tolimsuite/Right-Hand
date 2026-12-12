package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record StoryboardShot(Id shotId, Id sceneId, int ordinal, String prompt, long durationMs,
                             Id referenceAssetId, String referenceUri, StoryboardShotStatus status,
                             Instant createdAt, Instant updatedAt) {

    public static final int MAX_PROMPT_LENGTH = 4000;
    public static final int MAX_REFERENCE_URI_LENGTH = 2048;
    public static final long MAX_DURATION_MS = 3_600_000L;

    public StoryboardShot {
        Validate.notNull(shotId, "shotId");
        Validate.notNull(sceneId, "sceneId");
        Validate.range(ordinal, "ordinal", 0, Integer.MAX_VALUE);
        if (prompt != null) {
            Validate.lengthBetween(prompt, "prompt", 1, MAX_PROMPT_LENGTH);
        }
        Validate.range(durationMs, "durationMs", 0, MAX_DURATION_MS);
        if (referenceUri != null) {
            Validate.lengthBetween(referenceUri, "referenceUri", 1, MAX_REFERENCE_URI_LENGTH);
        }
        Validate.notNull(status, "status");
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
        Validate.isTrue(!updatedAt.isBefore(createdAt), CommunalErrorCode.INVALID_ARGUMENT, "updatedAt");
    }

    public StoryboardShot revised(String newPrompt, long newDurationMs, Id newReferenceAssetId,
                                  String newReferenceUri, StoryboardShotStatus newStatus, Instant at) {
        return new StoryboardShot(shotId, sceneId, ordinal, newPrompt, newDurationMs, newReferenceAssetId,
                newReferenceUri, newStatus, createdAt, at);
    }
}
