package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CanvasCommentRepository {

    void save(CanvasComment comment);

    Optional<CanvasComment> findById(Id canvasId, Id commentId);

    List<CanvasComment> findByCanvas(Id canvasId, Id nodeId, CanvasCommentStatus status, int limit, int offset);

    long countByCanvas(Id canvasId, Id nodeId, CanvasCommentStatus status);

    boolean updateStatus(Id canvasId, Id commentId, CanvasCommentStatus status, Instant updatedAt);

    boolean delete(Id canvasId, Id commentId);
}
