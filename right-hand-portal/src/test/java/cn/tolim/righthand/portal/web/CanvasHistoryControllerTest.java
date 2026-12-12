package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.snapshot.CanvasRestoreService;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class CanvasHistoryControllerTest {

    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final HistoryFixture fixture = new HistoryFixture();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasHistoryController(
                    new CanvasRestoreService(fixture, fixture, fixture), fixture))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void historyReturnsSnapshotMetaAndCurrentVersion() throws Exception {
        fixture.canvas = canvas(5, "current");
        fixture.snapshots.add(new Snapshot(canvas(4, "four"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T03:00:00Z")));
        fixture.snapshots.add(new Snapshot(canvas(2, "two"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T02:00:00Z")));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history", CANVAS_ID.value())
                        .param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.currentVersion").value(5))
                .andExpect(jsonPath("$.snapshots.length()").value(2))
                .andExpect(jsonPath("$.snapshots[0].version").value(4))
                .andExpect(jsonPath("$.snapshots[0].takenAt").value("2026-01-02T03:00:00Z"))
                .andExpect(jsonPath("$.snapshots[1].version").value(2));

        assertEquals(List.of(20), fixture.listLimits);
    }

    @Test
    void historyDefaultsTheLimit() throws Exception {
        fixture.canvas = canvas(5, "current");

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshots.length()").value(0));

        assertEquals(List.of(20), fixture.listLimits);
    }

    @Test
    void historyRejectsAnUnknownCanvas() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history", CANVAS_ID.value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_2004"));
    }

    @Test
    void historyRejectsAnUnparseableLimit() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history", CANVAS_ID.value())
                        .param("limit", "many"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void historyRejectsAnOutOfRangeLimit() throws Exception {
        fixture.canvas = canvas(5, "current");

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history", CANVAS_ID.value())
                        .param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void restoreReturnsTheRestoredCanvasView() throws Exception {
        fixture.canvas = canvas(5, "current");
        fixture.snapshots.add(new Snapshot(canvas(3, "historical"), CanvasDocument.empty(),
                Instant.parse("2026-01-02T03:00:00Z")));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history/{version}/restore", CANVAS_ID.value(), 3)
                        .contentType(APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.version").value(6))
                .andExpect(jsonPath("$.nodes[0].data.content").value("historical"));

        assertEquals(List.of(5L), fixture.savedExpectedVersions);
        assertEquals(6, fixture.canvas.version());
    }

    @Test
    void restoreAppliesTheSnapshotTitleAndViewport() throws Exception {
        fixture.canvas = canvas(5, "current");
        fixture.storeDocument(new CanvasDocument("Current", Map.of("x", 1, "y", 2, "zoom", 3)));
        CanvasDocument historical = new CanvasDocument("Historical", Map.of("x", 12, "y", 34, "zoom", 2));
        fixture.snapshots.add(new Snapshot(canvas(3, "historical"), historical,
                Instant.parse("2026-01-02T03:00:00Z")));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history/{version}/restore", CANVAS_ID.value(), 3)
                        .contentType(APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Historical"))
                .andExpect(jsonPath("$.viewport.x").value(12))
                .andExpect(jsonPath("$.viewport.y").value(34))
                .andExpect(jsonPath("$.viewport.zoom").value(2));

        assertEquals(1, fixture.savedDocuments.size());
        assertEquals(historical, fixture.savedDocuments.getFirst().document());
        assertEquals(6, fixture.savedDocuments.getFirst().expectedVersion());
    }

    @Test
    void restoreKeepsTheCurrentDocumentForLegacySnapshots() throws Exception {
        fixture.canvas = canvas(5, "current");
        fixture.storeDocument(new CanvasDocument("Current", Map.of("x", 1, "y", 2, "zoom", 3)));
        fixture.snapshots.add(new Snapshot(canvas(3, "historical"), null,
                Instant.parse("2026-01-02T03:00:00Z")));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history/{version}/restore", CANVAS_ID.value(), 3)
                        .contentType(APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Current"))
                .andExpect(jsonPath("$.viewport.zoom").value(3));

        assertTrue(fixture.savedDocuments.isEmpty());
    }

    @Test
    void restoreRejectsAnUnknownSnapshotVersion() throws Exception {
        fixture.canvas = canvas(5, "current");

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history/{version}/restore", CANVAS_ID.value(), 2)
                        .contentType(APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_2005"));

        assertEquals(List.of(), fixture.savedExpectedVersions);
    }

    @Test
    void restoreRejectsAnUnknownCanvas() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history/{version}/restore", CANVAS_ID.value(), 2)
                        .contentType(APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_2004"));
    }

    @Test
    void restoreRejectsAnUnparseableVersion() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/history/{version}/restore", CANVAS_ID.value(), "latest")
                        .contentType(APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static Canvas canvas(long version, String content) {
        CanvasNode node = new CanvasNode(Id.generate(), "text", 1, 2, 120, 40, Map.of("content", content));
        return new Canvas(CANVAS_ID, version, List.of(node), List.of());
    }

    private record Snapshot(Canvas canvas, CanvasDocument document, Instant takenAt) {
    }

    private record SavedDocument(Id canvasId, CanvasDocument document, long expectedVersion) {
    }

    private static final class HistoryFixture implements CanvasRepository, CanvasSnapshotRepository,
            CanvasDocumentRepository {

        private Canvas canvas;
        private final Map<Id, CanvasDocument> documents = new HashMap<>();
        private final List<Snapshot> snapshots = new ArrayList<>();
        private final List<SavedDocument> savedDocuments = new ArrayList<>();
        private final List<Integer> listLimits = new ArrayList<>();
        private final List<Long> savedExpectedVersions = new ArrayList<>();

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(canvas);
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return canvas == null ? List.of() : List.of(canvas);
        }

        @Override
        public long count() {
            return canvas == null ? 0 : 1;
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            savedExpectedVersions.add(expectedVersion);
            this.canvas = canvas;
        }

        @Override
        public void delete(Id canvasId) {
            canvas = null;
        }

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            savedDocuments.add(new SavedDocument(canvasId, document, expectedVersion));
            documents.put(canvasId, document);
        }

        void storeDocument(CanvasDocument document) {
            documents.put(CANVAS_ID, document);
        }

        @Override
        public void save(Canvas canvas, CanvasDocument document, Instant takenAt) {
            snapshots.add(new Snapshot(canvas, document, takenAt));
        }

        @Override
        public List<Canvas> recent(Id canvasId, int limit) {
            return snapshots.stream().map(Snapshot::canvas).limit(limit).toList();
        }

        @Override
        public Optional<Instant> latestTakenAt(Id canvasId) {
            return snapshots.isEmpty() ? Optional.empty() : Optional.of(snapshots.getLast().takenAt());
        }

        @Override
        public Optional<CanvasSnapshot> findByVersion(Id canvasId, long version) {
            return snapshots.stream()
                    .filter(snapshot -> snapshot.canvas().version() == version)
                    .findFirst()
                    .map(snapshot -> new CanvasSnapshot(snapshot.canvas(), snapshot.document()));
        }

        @Override
        public List<CanvasSnapshotMeta> list(Id canvasId, int limit) {
            listLimits.add(limit);
            return snapshots.stream()
                    .limit(limit)
                    .map(snapshot -> new CanvasSnapshotMeta(canvasId, snapshot.canvas().version(), snapshot.takenAt()))
                    .toList();
        }

        @Override
        public void prune(Id canvasId, int keep) {
        }
    }
}
