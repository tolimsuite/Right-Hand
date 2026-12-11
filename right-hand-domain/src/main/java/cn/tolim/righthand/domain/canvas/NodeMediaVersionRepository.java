package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;

public interface NodeMediaVersionRepository {

    void save(NodeMediaVersion version);

    int maxVersion(Id canvasId, Id nodeId);

    List<NodeMediaVersion> findByNode(Id canvasId, Id nodeId, int limit, int offset);

    long countByNode(Id canvasId, Id nodeId);

    int pruneBelow(Id canvasId, Id nodeId, int oldestKeptVersion);
}
