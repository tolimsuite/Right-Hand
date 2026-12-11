package cn.tolim.righthand.domain.asset;

import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssetRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final InMemoryAssetRepository repository = new InMemoryAssetRepository();

    @Test
    void findByCanvasReturnsOnlyAssetsOfThatCanvas() {
        Id canvasId = Id.generate();
        MediaAsset canvasAsset = asset(canvasId);
        repository.save(canvasAsset);
        repository.save(asset(Id.generate()));

        List<MediaAsset> assets = repository.findByCanvas(canvasId);

        assertEquals(List.of(canvasAsset), assets);
    }

    @Test
    void findByCanvasReturnsAnEmptyListWithoutMatchingAssets() {
        assertTrue(repository.findByCanvas(Id.generate()).isEmpty());
        repository.save(asset(null));

        assertTrue(repository.findByCanvas(Id.generate()).isEmpty());
    }

    private static MediaAsset asset(Id canvasId) {
        return new MediaAsset(Id.generate(), null, canvasId, "file:///assets/a.png", "image/png",
                10L, null, null, null, null, CREATED_AT);
    }

    private static final class InMemoryAssetRepository implements AssetRepository {

        private final Map<Id, MediaAsset> assets = new HashMap<>();
        private final Map<Id, Instant> deletedAt = new HashMap<>();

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
            return assets.values().stream()
                    .filter(asset -> taskId.equals(asset.taskId()))
                    .toList();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return assets.values().stream()
                    .filter(asset -> canvasId.equals(asset.canvasId()))
                    .toList();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            deletedAt.put(assetId, at);
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            return deletedAt.entrySet().stream()
                    .filter(entry -> entry.getValue().isBefore(cutoff))
                    .map(entry -> assets.get(entry.getKey()))
                    .filter(asset -> asset != null)
                    .limit(limit)
                    .toList();
        }

        @Override
        public void purge(Id assetId) {
            assets.remove(assetId);
            deletedAt.remove(assetId);
        }
    }
}
