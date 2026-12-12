package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record TimelineClip(Id clipId, Id trackId, Id assetId, long startMs, long endMs, long offsetMs,
                           String subtitleText, Instant createdAt, Instant updatedAt) {

    public static final int MAX_SUBTITLE_LENGTH = 4000;

    public TimelineClip {
        Validate.notNull(clipId, "clipId");
        Validate.notNull(trackId, "trackId");
        Validate.range(startMs, "startMs", 0, Long.MAX_VALUE);
        Validate.isTrue(endMs > startMs, CommunalErrorCode.INVALID_ARGUMENT, "endMs");
        Validate.range(offsetMs, "offsetMs", 0, Long.MAX_VALUE);
        if (subtitleText != null) {
            Validate.lengthBetween(subtitleText, "subtitleText", 1, MAX_SUBTITLE_LENGTH);
        }
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
        Validate.isTrue(!updatedAt.isBefore(createdAt), CommunalErrorCode.INVALID_ARGUMENT, "updatedAt");
    }

    public TimelineClip revised(Id newAssetId, long newStartMs, long newEndMs, long newOffsetMs,
                                String newSubtitleText, Instant at) {
        return new TimelineClip(clipId, trackId, newAssetId, newStartMs, newEndMs, newOffsetMs, newSubtitleText,
                createdAt, at);
    }
}
