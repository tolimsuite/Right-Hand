package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.util.Optional;

public interface CanvasRepository {

    Optional<Canvas> findById(Id canvasId);

    void save(Canvas canvas, long expectedVersion);
}
