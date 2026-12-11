package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.canvas.CanvasComment;

public record CommentView(String commentId, String canvasId, String nodeId, String parentId, String authorId,
                          String body, String status, String createdAt, String updatedAt) {

    public static CommentView of(CanvasComment comment) {
        return new CommentView(comment.commentId().value(), comment.canvasId().value(),
                comment.nodeId() == null ? null : comment.nodeId().value(),
                comment.parentId() == null ? null : comment.parentId().value(),
                comment.authorId(), comment.body(), comment.status().wireValue(),
                comment.createdAt().toString(), comment.updatedAt().toString());
    }
}
