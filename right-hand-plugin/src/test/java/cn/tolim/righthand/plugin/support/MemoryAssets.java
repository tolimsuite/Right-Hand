package cn.tolim.righthand.plugin.support;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class MemoryAssets implements AssetRepository {

    private final Map<Id, MediaAsset> assets = new LinkedHashMap<>();

    @Override
    public void save(MediaAsset asset) {
        assets.put(asset.assetId(), asset);
    }

    @Override
    public Optional<MediaAsset> findById(Id assetId) {
        return Optional.ofNullable(assets.get(assetId));
    }

    @Override
    public List<MediaAsset> findByTask(Id taskId) {
        return assets.values().stream().filter(asset -> taskId.equals(asset.taskId())).toList();
    }

    @Override
    public List<MediaAsset> findByCanvas(Id canvasId) {
        return assets.values().stream().filter(asset -> canvasId.equals(asset.canvasId())).toList();
    }

    @Override
    public void softDelete(Id assetId, Instant at) {
        assets.remove(assetId);
    }

    @Override
    public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
        return List.of();
    }

    @Override
    public void purge(Id assetId) {
        assets.remove(assetId);
    }
}
