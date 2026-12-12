package cn.tolim.righthand.canvas.snapshot;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshot;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotMeta;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasRestoreServiceTest {

    private final Id canvasId = Id.generate();
    private final FakeCanvasRepository canvasRepository = new FakeCanvasRepository();
    private final FakeSnapshotRepository snapshotRepository = new FakeSnapshotRepository();
    private final FakeDocumentRepository documentRepository = new FakeDocumentRepository();
    private final CanvasRestoreService service =
            new CanvasRestoreService(canvasRepository, snapshotRepository, documentRepository);

    @Test
    void historyReturnsSnapshotMetaAndCurrentVersion() {
        canvasRepository.canvas = canvas(5, "current");
        snapshotRepository.saved.add(new Snapshot(canvas(4, "four"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T03:00:00Z")));
        snapshotRepository.saved.add(new Snapshot(canvas(2, "two"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T02:00:00Z")));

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
                assertThrows(BizException.class,
                        () -> service.history(canvasId, CanvasSnapshotRepository.HISTORY_LIMIT + 1)).errorCode());
    }

    @Test
    void restoreForcesASnapshotAndSavesTheNextVersion() {
        canvasRepository.canvas = canvas(5, "current");
        Canvas historical = canvas(3, "historical");
        snapshotRepository.saved.add(new Snapshot(historical, CanvasDocument.empty(),
                Instant.parse("2026-01-02T03:00:00Z")));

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
    void restorePrunesToTheConfiguredHistoryLimit() {
        CanvasRestoreService bounded =
                new CanvasRestoreService(canvasRepository, snapshotRepository, documentRepository, 5);
        canvasRepository.canvas = canvas(5, "current");
        snapshotRepository.saved.add(new Snapshot(canvas(3, "historical"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T03:00:00Z")));

        bounded.restore(canvasId, 3);

        assertEquals(List.of(5), snapshotRepository.pruned);
    }

    @Test
    void restoreAppliesTheSnapshotDocument() {
        canvasRepository.canvas = canvas(5, "current");
        CanvasDocument historical = new CanvasDocument("Historical", Map.of("x", 12, "y", 34, "zoom", 2));
        snapshotRepository.saved.add(new Snapshot(canvas(3, "historical"), historical,
                Instant.parse("2026-01-02T03:00:00Z")));

        Canvas restored = service.restore(canvasId, 3);

        SavedDocument saved = documentRepository.saved.getLast();
        assertEquals(canvasId, saved.canvasId());
        assertEquals(historical, saved.document());
        assertEquals(restored.version(), saved.expectedVersion());
    }

    @Test
    void restoreSnapshotsTheCurrentDocumentBeforeOverwritingIt() {
        canvasRepository.canvas = canvas(5, "current");
        CanvasDocument current = new CanvasDocument("Current", Map.of("x", 1, "y", 2, "zoom", 3));
        documentRepository.documents.put(canvasId, current);
        snapshotRepository.saved.add(new Snapshot(canvas(3, "historical"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T03:00:00Z")));

        service.restore(canvasId, 3);

        assertEquals(current, snapshotRepository.saved.getLast().document());
    }

    @Test
    void restoreKeepsTheCurrentDocumentForLegacySnapshots() {
        canvasRepository.canvas = canvas(5, "current");
        CanvasDocument current = new CanvasDocument("Current", Map.of("x", 1, "y", 2, "zoom", 3));
        documentRepository.documents.put(canvasId, current);
        snapshotRepository.saved.add(new Snapshot(canvas(3, "historical"), null,
                Instant.parse("2026-01-02T03:00:00Z")));

        service.restore(canvasId, 3);

        assertTrue(documentRepository.saved.isEmpty());
        assertEquals(current, documentRepository.documents.get(canvasId));
        assertEquals(current, snapshotRepository.saved.getLast().document());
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
        snapshotRepository.saved.add(new Snapshot(canvas(4, "four"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T03:00:00Z")));

        assertEquals(CanvasErrorCode.SNAPSHOT_NOT_FOUND, assertThrows(BizException.class,
                () -> service.restore(canvasId, 3)).errorCode());
        assertTrue(canvasRepository.savedExpectedVersions.isEmpty());
        assertEquals(1, snapshotRepository.saved.size());
        assertEquals(4, snapshotRepository.saved.getLast().canvas().version());
        assertTrue(snapshotRepository.pruned.isEmpty());
        assertTrue(documentRepository.saved.isEmpty());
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

    private record Snapshot(Canvas canvas, CanvasDocument document, Instant takenAt) {
    }

    private record SavedDocument(Id canvasId, CanvasDocument document, long expectedVersion) {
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
        public void save(Canvas canvas, CanvasDocument document, Instant takenAt) {
            saved.add(new Snapshot(canvas, document, takenAt));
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
        public Optional<CanvasSnapshot> findByVersion(Id canvasId, long version) {
            return saved.stream()
                    .filter(snapshot -> snapshot.canvas().version() == version)
                    .findFirst()
                    .map(snapshot -> new CanvasSnapshot(snapshot.canvas(), snapshot.document()));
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

    private static final class FakeDocumentRepository implements CanvasDocumentRepository {

        private final Map<Id, CanvasDocument> documents = new HashMap<>();
        private final List<SavedDocument> saved = new ArrayList<>();

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            saved.add(new SavedDocument(canvasId, document, expectedVersion));
            documents.put(canvasId, document);
        }
    }
}
