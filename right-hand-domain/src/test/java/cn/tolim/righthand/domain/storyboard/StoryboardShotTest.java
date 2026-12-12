package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StoryboardShotTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(60);

    @Test
    void buildsAShotWithDurationReferenceAndStatus() {
        Id assetId = Id.generate();
        StoryboardShot shot = new StoryboardShot(Id.generate(), Id.generate(), 0, "A lone rider", 2500L, assetId,
                "s3://bucket/ref.png", StoryboardShotStatus.READY, CREATED_AT, CREATED_AT);

        assertEquals("A lone rider", shot.prompt());
        assertEquals(2500L, shot.durationMs());
        assertEquals(assetId, shot.referenceAssetId());
        assertEquals("s3://bucket/ref.png", shot.referenceUri());
        assertEquals(StoryboardShotStatus.READY, shot.status());
    }

    @Test
    void buildsAShotWithoutPromptOrReference() {
        StoryboardShot shot = new StoryboardShot(Id.generate(), Id.generate(), 0, null, 0L, null, null,
                StoryboardShotStatus.DRAFT, CREATED_AT, CREATED_AT);

        assertNull(shot.prompt());
        assertNull(shot.referenceAssetId());
        assertNull(shot.referenceUri());
    }

    @Test
    void revisedKeepsIdentityAndReplacesThePrompt() {
        StoryboardShot shot = new StoryboardShot(Id.generate(), Id.generate(), 2, "old", 1000L, null, null,
                StoryboardShotStatus.DRAFT, CREATED_AT, CREATED_AT);
        Id assetId = Id.generate();

        StoryboardShot revised = shot.revised("new", 4000L, assetId, "s3://bucket/ref.mp4",
                StoryboardShotStatus.READY, UPDATED_AT);

        assertEquals(shot.shotId(), revised.shotId());
        assertEquals(shot.sceneId(), revised.sceneId());
        assertEquals(2, revised.ordinal());
        assertEquals("new", revised.prompt());
        assertEquals(4000L, revised.durationMs());
        assertEquals(assetId, revised.referenceAssetId());
        assertEquals(StoryboardShotStatus.READY, revised.status());
        assertEquals(UPDATED_AT, revised.updatedAt());
    }

    @Test
    void rejectsNegativeOrdinalsAndDurationsBeyondTheLimit() {
        Id sceneId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardShot(Id.generate(), sceneId, -1, "prompt", 0L, null, null,
                        StoryboardShotStatus.DRAFT, CREATED_AT, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardShot(Id.generate(), sceneId, 0, "prompt", -1L, null, null,
                        StoryboardShotStatus.DRAFT, CREATED_AT, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardShot(Id.generate(), sceneId, 0, "prompt",
                        StoryboardShot.MAX_DURATION_MS + 1, null, null, StoryboardShotStatus.DRAFT, CREATED_AT,
                        CREATED_AT)).errorCode());
    }

    @Test
    void rejectsOverlongPromptsAndReferenceUris() {
        Id sceneId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardShot(Id.generate(), sceneId, 0, "p".repeat(StoryboardShot.MAX_PROMPT_LENGTH + 1),
                        0L, null, null, StoryboardShotStatus.DRAFT, CREATED_AT, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardShot(Id.generate(), sceneId, 0, "prompt", 0L, null,
                        "u".repeat(StoryboardShot.MAX_REFERENCE_URI_LENGTH + 1), StoryboardShotStatus.DRAFT,
                        CREATED_AT, CREATED_AT)).errorCode());
    }

    @Test
    void rejectsMissingStatusAndClockBackwards() {
        Id sceneId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardShot(Id.generate(), sceneId, 0, "prompt", 0L, null, null, null, CREATED_AT,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new StoryboardShot(Id.generate(), sceneId, 0, "prompt", 0L, null, null,
                        StoryboardShotStatus.DRAFT, CREATED_AT, CREATED_AT.minusSeconds(1))).errorCode());
    }
}
