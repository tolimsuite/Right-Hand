package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TimelineTrackTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(60);

    @Test
    void buildsATrackWithItsTypeAndOrdinal() {
        TimelineTrack track = track();

        assertEquals(TimelineTrackType.VIDEO, track.trackType());
        assertEquals(0, track.ordinal());
        assertEquals(CREATED_AT, track.createdAt());
    }

    @Test
    void revisedKeepsIdentityAndReplacesTypeAndOrdinal() {
        TimelineTrack track = track();

        TimelineTrack revised = track.revised(TimelineTrackType.AUDIO, 3, UPDATED_AT);

        assertEquals(track.trackId(), revised.trackId());
        assertEquals(track.canvasId(), revised.canvasId());
        assertEquals(TimelineTrackType.AUDIO, revised.trackType());
        assertEquals(3, revised.ordinal());
        assertEquals(UPDATED_AT, revised.updatedAt());
    }

    @Test
    void rejectsNegativeOrdinalsOrMissingValues() {
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineTrack(Id.generate(), canvasId, TimelineTrackType.VIDEO, -1, CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineTrack(Id.generate(), canvasId, null, 0, CREATED_AT, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineTrack(Id.generate(), null, TimelineTrackType.VIDEO, 0, CREATED_AT, CREATED_AT))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineTrack(Id.generate(), canvasId, TimelineTrackType.VIDEO, 0, CREATED_AT,
                        CREATED_AT.minusSeconds(1))).errorCode());
    }

    private static TimelineTrack track() {
        return new TimelineTrack(Id.generate(), Id.generate(), TimelineTrackType.VIDEO, 0, CREATED_AT, CREATED_AT);
    }
}
