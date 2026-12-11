package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface ShareRepository {

    void save(CanvasShare share);

    Optional<CanvasShare> findByToken(String token);

    List<CanvasShare> findByCanvas(Id canvasId);

    boolean revoke(Id shareId);
}
