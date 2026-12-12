package cn.tolim.righthand.canvas.node;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.NodeMediaVersion;
import cn.tolim.righthand.domain.canvas.NodeMediaVersionRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class NodeMediaVersionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id NODE_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final Canvases canvases = new Canvases();
    private final Versions versions = new Versions();
    private final NodeMediaVersionService service = new NodeMediaVersionService(canvases, versions,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void recordStartsAtVersionOne() {
        canvases.store(CANVAS_ID);

        NodeMediaVersion recorded = service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", "author");

        assertEquals(1, recorded.version());
        assertEquals(NOW, recorded.createdAt());
        assertEquals(1, versions.count());
    }

    @Test
    void recordIncrementsTheVersionPerNode() {
        canvases.store(CANVAS_ID);
        Id otherNode = Id.generate();

        service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", null);
        NodeMediaVersion second = service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", null);
        NodeMediaVersion other = service.record(CANVAS_ID, otherNode, Id.generate(), "video/mp4", null);

        assertEquals(2, second.version());
        assertEquals(1, other.version());
    }

    @Test
    void recordKeepsOnlyTheMostRecentVersions() {
        canvases.store(CANVAS_ID);

        for (int index = 0; index < NodeMediaVersionService.RETAINED_VERSIONS; index++) {
            service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", null);
        }
        assertEquals(NodeMediaVersionService.RETAINED_VERSIONS, versions.count());

        NodeMediaVersion latest = service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", null);

        assertEquals(NodeMediaVersionService.RETAINED_VERSIONS + 1, latest.version());
        assertEquals(NodeMediaVersionService.RETAINED_VERSIONS, versions.count());
        assertEquals(2, versions.findByNode(CANVAS_ID, NODE_ID, 1, NodeMediaVersionService.RETAINED_VERSIONS - 1)
                .getFirst().version());
    }

    @Test
    void listPagesNewestFirst() {
        canvases.store(CANVAS_ID);
        NodeMediaVersion first = service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", null);
        NodeMediaVersion second = service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", null);

        var page = service.list(CANVAS_ID, NODE_ID, PageRequest.of(0, 1));

        assertEquals(List.of(second), page.items());
        assertEquals(2, page.total());
        assertEquals(first, service.list(CANVAS_ID, NODE_ID, PageRequest.of(1, 1)).items().getFirst());
    }

    @Test
    void recordAndListRejectAnUnknownCanvas() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.record(CANVAS_ID, NODE_ID, Id.generate(), "image/png", null)).errorCode());
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.list(CANVAS_ID, NODE_ID, PageRequest.of(0, 10))).errorCode());
    }

    private static final class Canvases implements CanvasRepository {

        private final Map<Id, Canvas> stored = new LinkedHashMap<>();

        void store(Id canvasId) {
            stored.put(canvasId, new Canvas(canvasId, 0, List.of(), List.of()));
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(stored.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(stored.values());
        }

        @Override
        public long count() {
            return stored.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            stored.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            stored.remove(canvasId);
        }
    }

    private static final class Versions implements NodeMediaVersionRepository {

        private final List<NodeMediaVersion> stored = new ArrayList<>();

        @Override
        public void save(NodeMediaVersion version) {
            stored.add(version);
        }

        @Override
        public int maxVersion(Id canvasId, Id nodeId) {
            return stored.stream()
                    .filter(version -> version.nodeId().equals(nodeId))
                    .mapToInt(NodeMediaVersion::version)
                    .max()
                    .orElse(0);
        }

        @Override
        public List<NodeMediaVersion> findByNode(Id canvasId, Id nodeId, int limit, int offset) {
            List<NodeMediaVersion> filtered = stored.stream()
                    .filter(version -> version.nodeId().equals(nodeId))
                    .sorted((left, right) -> Integer.compare(right.version(), left.version()))
                    .toList();
            return filtered.subList(Math.min(offset, filtered.size()),
                    Math.min(offset + limit, filtered.size()));
        }

        @Override
        public long countByNode(Id canvasId, Id nodeId) {
            return stored.stream().filter(version -> version.nodeId().equals(nodeId)).count();
        }

        @Override
        public int pruneBelow(Id canvasId, Id nodeId, int oldestKeptVersion) {
            int before = stored.size();
            stored.removeIf(version -> version.nodeId().equals(nodeId) && version.version() < oldestKeptVersion);
            return before - stored.size();
        }

        long count() {
            return stored.size();
        }
    }
}
