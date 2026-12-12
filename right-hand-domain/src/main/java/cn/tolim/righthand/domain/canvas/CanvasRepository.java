package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface CanvasRepository {

    Optional<Canvas> findById(Id canvasId);

    default boolean exists(Id canvasId) {
        return findById(canvasId).isPresent();
    }

    List<Canvas> findAll(int limit, int offset);

    long count();

    void save(Canvas canvas, long expectedVersion);

    void delete(Id canvasId);
}
