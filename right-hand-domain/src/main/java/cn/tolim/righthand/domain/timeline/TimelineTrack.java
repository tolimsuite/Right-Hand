package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record TimelineTrack(Id trackId, Id canvasId, TimelineTrackType trackType, int ordinal,
                            Instant createdAt, Instant updatedAt) {

    public TimelineTrack {
        Validate.notNull(trackId, "trackId");
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(trackType, "trackType");
        Validate.range(ordinal, "ordinal", 0, Integer.MAX_VALUE);
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
        Validate.isTrue(!updatedAt.isBefore(createdAt), CommunalErrorCode.INVALID_ARGUMENT, "updatedAt");
    }

    public TimelineTrack revised(TimelineTrackType newType, int newOrdinal, Instant at) {
        return new TimelineTrack(trackId, canvasId, newType, newOrdinal, createdAt, at);
    }
}
