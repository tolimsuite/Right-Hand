package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssetGcServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");
    private static final Instant CREATED_AT = Instant.parse("2026-12-01T00:00:00Z");
    private static final Duration RETENTION = Duration.ofDays(1);

    private final FakeAssetRepository assets = new FakeAssetRepository();
    private final FakeObjectStorage storage = new FakeObjectStorage();
    private final AssetGcService service =
            new AssetGcService(assets, storage, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void purgesDeletedAssetsWhoseObjectIsRemoved() {
        MediaAsset first = deletedAsset("file:///assets/a.png");
        MediaAsset second = deletedAsset("file:///assets/b.png");
        assets.deleted.add(first);
        assets.deleted.add(second);

        AssetGcResult result = service.purge(RETENTION, 10);

        assertEquals(2, result.purged());
        assertTrue(result.complete());
        assertEquals(List.of(first.uri(), second.uri()), storage.deleted);
        assertEquals(Set.of(first.assetId(), second.assetId()), assets.purged);
    }

    @Test
    void keepsTheRowWhenTheStoredObjectCannotBeDeleted() {
        MediaAsset failing = deletedAsset("file:///assets/broken.png");
        MediaAsset healthy = deletedAsset("file:///assets/ok.png");
        assets.deleted.add(failing);
        assets.deleted.add(healthy);
        BizException failure = new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, "storage");
        storage.deleteFailures.put(failing.uri(), failure);

        AssetGcResult result = service.purge(RETENTION, 10);

        assertEquals(1, result.purged());
        assertFalse(result.complete());
        assertEquals(List.of(failing.assetId().value()), result.failures().stream()
                .map(AssetGcFailure::assetId)
                .toList());
        assertEquals(Set.of(healthy.assetId()), assets.purged);
    }

    @Test
    void reportsPurgeFailuresAndContinuesWithTheRest() {
        MediaAsset failing = deletedAsset("file:///assets/locked.png");
        MediaAsset healthy = deletedAsset("file:///assets/free.png");
        assets.deleted.add(failing);
        assets.deleted.add(healthy);
        assets.purgeFailures.put(failing.assetId(), new IllegalStateException("row locked"));

        AssetGcResult result = service.purge(RETENTION, 10);

        assertEquals(1, result.purged());
        assertEquals("row locked", result.failures().getFirst().reason());
        assertEquals(failing.assetId().value(), result.failures().getFirst().assetId());
        assertEquals(Set.of(healthy.assetId()), assets.purged);
    }

    @Test
    void purgesTheRowWhenTheStoredObjectIsAlreadyGone() {
        MediaAsset missing = deletedAsset("file:///assets/gone.png");
        assets.deleted.add(missing);
        storage.missing.add(missing.uri());

        AssetGcResult result = service.purge(RETENTION, 10);

        assertEquals(1, result.purged());
        assertTrue(result.complete());
        assertEquals(Set.of(missing.assetId()), assets.purged);
    }

    @Test
    void derivesTheCutoffFromTheClockAndPassesTheBatchSize() {
        assets.deleted.add(deletedAsset("file:///assets/a.png"));

        service.purge(RETENTION, 7);

        assertEquals(NOW.minus(RETENTION), assets.requestedCutoff);
        assertEquals(7, assets.requestedLimit);
    }

    @Test
    void purgesBeforeAnExplicitCutoff() {
        MediaAsset asset = deletedAsset("file:///assets/a.png");
        assets.deleted.add(asset);

        AssetGcResult result = service.purgeBefore(NOW, 5);

        assertEquals(1, result.purged());
        assertEquals(NOW, assets.requestedCutoff);
        assertEquals(5, assets.requestedLimit);
    }

    @Test
    void rejectsANegativeRetentionOrAnOutOfRangeBatchSize() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.purge(Duration.ofMinutes(-1), 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.purge(null, 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.purge(RETENTION, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.purgeBefore(NOW, 1001)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.purgeBefore(null, 10)).errorCode());
    }

    @Test
    void rejectsInvalidResultAndFailureValues() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AssetGcResult(-1, List.of())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AssetGcResult(0, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AssetGcFailure(" ", "reason")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new AssetGcFailure(Id.generate().value(), " ")).errorCode());
    }

    @Test
    void failureReasonFallsBackToTheExceptionTypeWithoutAMessage() {
        AssetGcFailure failure = AssetGcFailure.of(Id.generate(), new IllegalStateException());

        assertEquals("IllegalStateException", failure.reason());
    }

    private static MediaAsset deletedAsset(String uri) {
        return new MediaAsset(Id.generate(), null, null, uri, "image/png", 10L, null, null, null, null,
                CREATED_AT);
    }

    private static final class FakeAssetRepository implements AssetRepository {

        private final List<MediaAsset> deleted = new ArrayList<>();
        private final Set<Id> purged = new LinkedHashSet<>();
        private final Map<Id, RuntimeException> purgeFailures = new LinkedHashMap<>();
        private Instant requestedCutoff;
        private int requestedLimit;

        @Override
        public void save(MediaAsset asset) {
            throw new AssertionError("save must not be called");
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            throw new AssertionError("findById must not be called");
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            throw new AssertionError("findByTask must not be called");
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            throw new AssertionError("findByCanvas must not be called");
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            throw new AssertionError("softDelete must not be called");
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            requestedCutoff = cutoff;
            requestedLimit = limit;
            return deleted.stream().limit(limit).toList();
        }

        @Override
        public void purge(Id assetId) {
            RuntimeException failure = purgeFailures.get(assetId);
            if (failure != null) {
                throw failure;
            }
            purged.add(assetId);
        }
    }

    private static final class FakeObjectStorage implements ObjectStorage {

        private final List<String> deleted = new ArrayList<>();
        private final Set<String> missing = new LinkedHashSet<>();
        private final Map<String, RuntimeException> deleteFailures = new LinkedHashMap<>();

        @Override
        public String put(byte[] content, String mediaType) {
            throw new AssertionError("put must not be called");
        }

        @Override
        public Optional<byte[]> get(String uri) {
            throw new AssertionError("get must not be called");
        }

        @Override
        public Optional<byte[]> getRange(String uri, long offset, int length) {
            throw new AssertionError("getRange must not be called");
        }

        @Override
        public boolean delete(String uri) {
            RuntimeException failure = deleteFailures.get(uri);
            if (failure != null) {
                throw failure;
            }
            deleted.add(uri);
            return !missing.contains(uri);
        }

        @Override
        public Optional<String> presign(String uri, Duration ttl) {
            throw new AssertionError("presign must not be called");
        }
    }
}
