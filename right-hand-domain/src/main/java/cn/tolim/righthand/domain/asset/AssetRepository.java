package cn.tolim.righthand.domain.asset;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AssetRepository {

    void save(MediaAsset asset);

    Optional<MediaAsset> findById(Id assetId);

    List<MediaAsset> findByTask(Id taskId);

    List<MediaAsset> findByCanvas(Id canvasId);

    void softDelete(Id assetId, Instant at);

    List<MediaAsset> findDeletedBefore(Instant cutoff, int limit);

    void purge(Id assetId);
}
