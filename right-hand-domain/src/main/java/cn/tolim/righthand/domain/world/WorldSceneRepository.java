package cn.tolim.righthand.domain.world;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface WorldSceneRepository {

    void save(WorldScene scene);

    void update(WorldScene scene);

    Optional<WorldScene> findById(Id canvasId, Id worldSceneId);

    List<WorldScene> findByCanvas(Id canvasId, int limit, int offset);

    long countByCanvas(Id canvasId);

    boolean delete(Id canvasId, Id worldSceneId);
}
