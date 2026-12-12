package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface CanvasEditLeaseRepository {

    Optional<LeaseRecord> find(Id canvasId, Id nodeId);

    Optional<LeaseRecord> findByToken(String token);

    List<LeaseRecord> findByCanvas(Id canvasId);

    void save(LeaseRecord lease);

    void delete(Id canvasId, Id nodeId);
}
