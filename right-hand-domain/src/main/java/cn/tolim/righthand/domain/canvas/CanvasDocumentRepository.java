package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.util.Optional;

public interface CanvasDocumentRepository {

    Optional<CanvasDocument> findByCanvasId(Id canvasId);

    void save(Id canvasId, CanvasDocument document, long expectedVersion);
}
