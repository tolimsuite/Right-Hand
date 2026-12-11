package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface CanvasTemplateRepository {

    void save(CanvasTemplate template);

    Optional<CanvasTemplate> findById(Id templateId);

    List<CanvasTemplate> findAll(int limit, int offset);

    long count();

    boolean delete(Id templateId);
}
