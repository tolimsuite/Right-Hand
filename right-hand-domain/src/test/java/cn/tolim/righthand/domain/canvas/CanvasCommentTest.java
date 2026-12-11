package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasCommentTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(30);

    @Test
    void buildsACommentOnACanvasWithoutANode() {
        CanvasComment comment = comment(null, null);

        assertNull(comment.nodeId());
        assertNull(comment.parentId());
        assertEquals(CanvasCommentStatus.OPEN, comment.status());
        assertEquals("hello", comment.body());
    }

    @Test
    void resolvedAtMarksTheCommentResolvedAndStampsTheUpdate() {
        CanvasComment resolved = comment(null, null).resolvedAt(UPDATED_AT);

        assertEquals(CanvasCommentStatus.RESOLVED, resolved.status());
        assertEquals(UPDATED_AT, resolved.updatedAt());
        assertEquals(CREATED_AT, resolved.createdAt());
    }

    @Test
    void rejectsABlankAuthor() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasComment(Id.generate(), Id.generate(), null, null, " ", "hello",
                        CanvasCommentStatus.OPEN, CREATED_AT, CREATED_AT)).errorCode());
    }

    @Test
    void rejectsAnOverlongAuthorOrBody() {
        Id commentId = Id.generate();
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasComment(commentId, canvasId, null, null, "a".repeat(129), "hello",
                        CanvasCommentStatus.OPEN, CREATED_AT, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasComment(commentId, canvasId, null, null, "author",
                        "b".repeat(CanvasComment.MAX_BODY_LENGTH + 1), CanvasCommentStatus.OPEN, CREATED_AT,
                        CREATED_AT)).errorCode());
    }

    @Test
    void rejectsAnUpdateInstantBeforeCreation() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasComment(Id.generate(), Id.generate(), null, null, "author", "hello",
                        CanvasCommentStatus.OPEN, CREATED_AT, CREATED_AT.minusSeconds(1))).errorCode());
    }

    private static CanvasComment comment(Id nodeId, Id parentId) {
        return new CanvasComment(Id.generate(), Id.generate(), nodeId, parentId, "author", "hello",
                CanvasCommentStatus.OPEN, CREATED_AT, CREATED_AT);
    }
}
