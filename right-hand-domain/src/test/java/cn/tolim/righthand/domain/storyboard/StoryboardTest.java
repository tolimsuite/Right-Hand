package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StoryboardTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(60);

    @Test
    void buildsAStoryboardWithItsCanvasAndStatus() {
        Id canvasId = Id.generate();
        Storyboard storyboard = storyboard(canvasId);

        assertEquals(canvasId, storyboard.canvasId());
        assertEquals("Opening", storyboard.title());
        assertEquals(StoryboardStatus.DRAFT, storyboard.status());
        assertEquals(CREATED_AT, storyboard.createdAt());
    }

    @Test
    void renamedKeepsIdentityAndStampsTheUpdate() {
        Storyboard storyboard = storyboard(Id.generate());

        Storyboard renamed = storyboard.renamed("Renamed", StoryboardStatus.ACTIVE, UPDATED_AT);

        assertEquals(storyboard.storyboardId(), renamed.storyboardId());
        assertEquals(storyboard.canvasId(), renamed.canvasId());
        assertEquals("Renamed", renamed.title());
        assertEquals(StoryboardStatus.ACTIVE, renamed.status());
        assertEquals(CREATED_AT, renamed.createdAt());
        assertEquals(UPDATED_AT, renamed.updatedAt());
    }

    @Test
    void rejectsBlankAndOverlongTitles() {
        Id storyboardId = Id.generate();
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new Storyboard(storyboardId, canvasId, " ", StoryboardStatus.DRAFT, CREATED_AT, CREATED_AT))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new Storyboard(storyboardId, canvasId, "a".repeat(Storyboard.MAX_TITLE_LENGTH + 1),
                        StoryboardStatus.DRAFT, CREATED_AT, CREATED_AT)).errorCode());
    }

    @Test
    void rejectsMissingIdentifiersStatusAndClockBackwards() {
        Id storyboardId = Id.generate();
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new Storyboard(null, canvasId, "Opening", StoryboardStatus.DRAFT, CREATED_AT, CREATED_AT))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new Storyboard(storyboardId, null, "Opening", StoryboardStatus.DRAFT, CREATED_AT, CREATED_AT))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new Storyboard(storyboardId, canvasId, "Opening", null, CREATED_AT, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new Storyboard(storyboardId, canvasId, "Opening", StoryboardStatus.DRAFT, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new Storyboard(storyboardId, canvasId, "Opening", StoryboardStatus.DRAFT, CREATED_AT,
                        CREATED_AT.minusSeconds(1))).errorCode());
    }

    private static Storyboard storyboard(Id canvasId) {
        return new Storyboard(Id.generate(), canvasId, "Opening", StoryboardStatus.DRAFT, CREATED_AT, CREATED_AT);
    }
}
