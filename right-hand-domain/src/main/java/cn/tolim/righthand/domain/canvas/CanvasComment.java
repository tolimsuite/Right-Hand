package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record CanvasComment(Id commentId, Id canvasId, Id nodeId, Id parentId, String authorId, String body,
                            CanvasCommentStatus status, Instant createdAt, Instant updatedAt) {

    public static final int MAX_AUTHOR_ID_LENGTH = 128;
    public static final int MAX_BODY_LENGTH = 4000;

    public CanvasComment {
        Validate.notNull(commentId, "commentId");
        Validate.notNull(canvasId, "canvasId");
        Validate.notBlank(authorId, "authorId");
        Validate.lengthBetween(authorId, "authorId", 1, MAX_AUTHOR_ID_LENGTH);
        Validate.notBlank(body, "body");
        Validate.lengthBetween(body, "body", 1, MAX_BODY_LENGTH);
        Validate.notNull(status, "status");
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
        Validate.isTrue(!updatedAt.isBefore(createdAt), CommunalErrorCode.INVALID_ARGUMENT, "updatedAt");
    }

    public CanvasComment resolvedAt(Instant at) {
        Validate.notNull(at, "at");
        return new CanvasComment(commentId, canvasId, nodeId, parentId, authorId, body,
                CanvasCommentStatus.RESOLVED, createdAt, at);
    }
}
