package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TimelineClipTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(60);

    @Test
    void buildsAClipWithItsSpanAndOffset() {
        Id assetId = Id.generate();
        TimelineClip clip = new TimelineClip(Id.generate(), Id.generate(), assetId, 1000L, 3000L, 250L, null,
                CREATED_AT, CREATED_AT);

        assertEquals(assetId, clip.assetId());
        assertEquals(1000L, clip.startMs());
        assertEquals(3000L, clip.endMs());
        assertEquals(250L, clip.offsetMs());
        assertNull(clip.subtitleText());
    }

    @Test
    void revisedKeepsIdentityAndReplacesTheSpan() {
        TimelineClip clip = new TimelineClip(Id.generate(), Id.generate(), null, 0L, 1000L, 0L, "hello",
                CREATED_AT, CREATED_AT);
        Id assetId = Id.generate();

        TimelineClip revised = clip.revised(assetId, 500L, 2000L, 100L, "updated", UPDATED_AT);

        assertEquals(clip.clipId(), revised.clipId());
        assertEquals(clip.trackId(), revised.trackId());
        assertEquals(assetId, revised.assetId());
        assertEquals(500L, revised.startMs());
        assertEquals(2000L, revised.endMs());
        assertEquals(100L, revised.offsetMs());
        assertEquals("updated", revised.subtitleText());
        assertEquals(UPDATED_AT, revised.updatedAt());
    }

    @Test
    void rejectsNegativeStartsAndEmptySpans() {
        Id trackId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineClip(Id.generate(), trackId, null, -1L, 1000L, 0L, null, CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineClip(Id.generate(), trackId, null, 1000L, 1000L, 0L, null, CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineClip(Id.generate(), trackId, null, 1000L, 500L, 0L, null, CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineClip(Id.generate(), trackId, null, 0L, 1000L, -1L, null, CREATED_AT,
                        CREATED_AT)).errorCode());
    }

    @Test
    void rejectsOverlongSubtitlesAndClockBackwards() {
        Id trackId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineClip(Id.generate(), trackId, null, 0L, 1000L, 0L,
                        "s".repeat(TimelineClip.MAX_SUBTITLE_LENGTH + 1), CREATED_AT, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new TimelineClip(Id.generate(), trackId, null, 0L, 1000L, 0L, null, CREATED_AT,
                        CREATED_AT.minusSeconds(1))).errorCode());
    }
}
