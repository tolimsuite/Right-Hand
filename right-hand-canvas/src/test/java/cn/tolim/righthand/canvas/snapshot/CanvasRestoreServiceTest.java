package cn.tolim.righthand.canvas.snapshot;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotMeta;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class CanvasRestoreServiceTest {

    private final Id canvasId = Id.generate();
    private final FakeCanvasRepository canvasRepository = new FakeCanvasRepository();
    private final FakeSnapshotRepository snapshotRepository = new FakeSnapshotRepository();
    private final CanvasRestoreService service =
            new CanvasRestoreService(canvasRepository, snapshotRepository);

    @Test
    void historyReturnsSnapshotMetaAndCurrentVersion() {
        canvasRepository.canvas = canvas(5, "current");
        snapshotRepository.saved.add(new Snapshot(canvas(4, "four"), Instant.parse("2026-01-02T03:00:00Z")));
        snapshotRepository.saved.add(new Snapshot(canvas(2, "two"), Instant.parse("2026-01-02T02:00:00Z")));

        CanvasRestoreService.CanvasHistory history = service.history(canvasId, 20);

        assertEquals(canvasId, history.canvasId());
        assertEquals(5, history.currentVersion());
        assertEquals(List.of(4L, 2L), history.snapshots().stream().map(CanvasSnapshotMeta::version).toList());
        assertEquals(20, snapshotRepository.listLimits.getFirst());
    }

    @Test
    void historyRejectsAnUnknownCanvas() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.history(canvasId, 20)).errorCode());
    }

    @Test
    void historyRejectsAnOutOfRangeLimit() {
        canvasRepository.canvas = canvas(1, "current");

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.history(canvasId, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.history(canvasId, 101)).errorCode());
    }

    @Test
    void restoreForcesASnapshotAndSavesTheNextVersion() {
        canvasRepository.canvas = canvas(5, "current");
        Canvas historical = canvas(3, "historical");
        snapshotRepository.saved.add(new Snapshot(historical, Instant.parse("2026-01-02T03:00:00Z")));

        Canvas restored = service.restore(canvasId, 3);

        assertEquals(6, restored.version());
        assertEquals("historical", restored.nodes().getFirst().data().get("content"));
        Canvas forced = snapshotRepository.saved.getLast().canvas();
        assertEquals(5, forced.version());
        assertEquals("current", forced.nodes().getFirst().data().get("content"));
        assertEquals(List.of(CanvasSnapshotRepository.HISTORY_LIMIT), snapshotRepository.pruned);
        assertEquals(5, canvasRepository.savedExpectedVersions.getFirst());
        assertEquals(restored, canvasRepository.canvas);
    }

    @Test
    void restoreRejectsAnUnknownCanvas() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.restore(canvasId, 3)).errorCode());
        assertTrue(canvasRepository.savedExpectedVersions.isEmpty());
    }

    @Test
    void restoreRejectsAnUnknownSnapshotVersionWithoutTouchingTheHistory() {
        canvasRepository.canvas = canvas(5, "current");
        snapshotRepository.saved.add(new Snapshot(canvas(4, "four"), Instant.parse("2026-01-02T03:00:00Z")));

        assertEquals(CanvasErrorCode.SNAPSHOT_NOT_FOUND, assertThrows(BizException.class,
                () -> service.restore(canvasId, 3)).errorCode());
        assertTrue(canvasRepository.savedExpectedVersions.isEmpty());
        assertEquals(1, snapshotRepository.saved.size());
        assertEquals(4, snapshotRepository.saved.getLast().canvas().version());
        assertTrue(snapshotRepository.pruned.isEmpty());
    }

    @Test
    void restoreRejectsANegativeVersion() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.restore(canvasId, -1)).errorCode());
    }

    private Canvas canvas(long version, String content) {
        CanvasNode node = new CanvasNode(Id.generate(), "text", 1, 2, 120, 40, Map.of("content", content));
        return new Canvas(canvasId, version, List.of(node), List.of());
    }

    private record Snapshot(Canvas canvas, Instant takenAt) {
    }

    private static final class FakeCanvasRepository implements CanvasRepository {

        private Canvas canvas;
        private final List<Long> savedExpectedVersions = new ArrayList<>();

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(canvas);
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.of();
        }

        @Override
        public long count() {
            return 0;
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            savedExpectedVersions.add(expectedVersion);
            this.canvas = canvas;
        }

        @Override
        public void delete(Id canvasId) {
        }
    }

    private static final class FakeSnapshotRepository implements CanvasSnapshotRepository {

        private final List<Snapshot> saved = new ArrayList<>();
        private final List<Integer> listLimits = new ArrayList<>();
        private final List<Integer> pruned = new ArrayList<>();

        @Override
        public void save(Canvas canvas, Instant takenAt) {
            saved.add(new Snapshot(canvas, takenAt));
        }

        @Override
        public List<Canvas> recent(Id canvasId, int limit) {
            return saved.stream().map(Snapshot::canvas).limit(limit).toList();
        }

        @Override
        public Optional<Instant> latestTakenAt(Id canvasId) {
            return saved.isEmpty() ? Optional.empty() : Optional.of(saved.getLast().takenAt());
        }

        @Override
        public Optional<Canvas> findByVersion(Id canvasId, long version) {
            return saved.stream()
                    .map(Snapshot::canvas)
                    .filter(canvas -> canvas.version() == version)
                    .findFirst();
        }

        @Override
        public List<CanvasSnapshotMeta> list(Id canvasId, int limit) {
            listLimits.add(limit);
            return saved.stream()
                    .limit(limit)
                    .map(snapshot -> new CanvasSnapshotMeta(canvasId, snapshot.canvas().version(), snapshot.takenAt()))
                    .toList();
        }

        @Override
        public void prune(Id canvasId, int keep) {
            pruned.add(keep);
        }
    }
}
