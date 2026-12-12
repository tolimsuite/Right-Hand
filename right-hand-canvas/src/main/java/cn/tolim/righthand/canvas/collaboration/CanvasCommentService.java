package cn.tolim.righthand.canvas.collaboration;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasComment;
import cn.tolim.righthand.domain.canvas.CanvasCommentRepository;
import cn.tolim.righthand.domain.canvas.CanvasCommentStatus;
import cn.tolim.righthand.domain.canvas.CanvasRepository;

import java.time.Clock;
import java.time.Instant;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class CanvasCommentService {

    private final CanvasRepository canvasRepository;
    private final CanvasCommentRepository commentRepository;
    private final Clock clock;

    public CanvasCommentService(CanvasRepository canvasRepository, CanvasCommentRepository commentRepository,
                                Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.commentRepository = Validate.notNull(commentRepository, "commentRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public CanvasComment create(Id canvasId, Id nodeId, String authorId, String body) {
        requireCanvas(canvasId);
        Instant now = clock.instant();
        CanvasComment comment = new CanvasComment(Id.generate(), canvasId, nodeId, null, authorId, body,
                CanvasCommentStatus.OPEN, now, now);
        commentRepository.save(comment);
        return comment;
    }

    public CanvasComment reply(Id canvasId, Id parentId, String authorId, String body) {
        CanvasComment parent = requireComment(canvasId, parentId);
        Instant now = clock.instant();
        CanvasComment reply = new CanvasComment(Id.generate(), canvasId, parent.nodeId(), parent.commentId(),
                authorId, body, CanvasCommentStatus.OPEN, now, now);
        commentRepository.save(reply);
        return reply;
    }

    public PageResponse<CanvasComment> list(Id canvasId, Id nodeId, CanvasCommentStatus status,
                                            PageRequest page) {
        Validate.notNull(page, "page");
        requireCanvas(canvasId);
        return PageResponse.of(
                commentRepository.findByCanvas(canvasId, nodeId, status, page.size(), (int) page.offset()),
                commentRepository.countByCanvas(canvasId, nodeId, status), page);
    }

    public CanvasComment resolve(Id canvasId, Id commentId) {
        CanvasComment comment = requireComment(canvasId, commentId);
        if (comment.status() == CanvasCommentStatus.RESOLVED) {
            return comment;
        }
        Instant now = clock.instant();
        if (!commentRepository.updateStatus(canvasId, commentId, CanvasCommentStatus.RESOLVED, now)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, commentId.value());
        }
        return comment.resolvedAt(now);
    }

    public void delete(Id canvasId, Id commentId) {
        requireComment(canvasId, commentId);
        if (!commentRepository.delete(canvasId, commentId)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, commentId.value());
        }
    }

    private CanvasComment requireComment(Id canvasId, Id commentId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(commentId, "commentId");
        return commentRepository.findById(canvasId, commentId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, commentId.value()));
    }

    private void requireCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
    }
}
