package cn.tolim.righthand.canvas.template;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasTemplate;
import cn.tolim.righthand.domain.canvas.CanvasTemplateRepository;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class CanvasTemplateServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id SOURCE_NODE_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id TARGET_NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final Id EDGE_ID = Id.of("44444444-4444-4444-4444-444444444444");

    private final Canvases canvases = new Canvases();
    private final Templates templates = new Templates();
    private final CanvasTemplateService service = new CanvasTemplateService(canvases, canvases, templates,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createSnapshotsTheSourceCanvasUnderANewTemplateId() {
        canvases.store(board());

        CanvasTemplate template = service.create(CANVAS_ID, "Starter", "A starter board", "general");

        assertEquals("Starter", template.name());
        assertEquals("general", template.category());
        assertEquals(NOW, template.createdAt());
        assertEquals(template.templateId(), template.snapshot().id());
        assertEquals(2, template.snapshot().nodes().size());
        assertEquals("Board", template.document().title());
        assertEquals(Optional.of(template), templates.findById(template.templateId()));
    }

    @Test
    void createFallsBackToAnEmptyDocumentWhenTheCanvasHasNone() {
        canvases.storeCanvasOnly(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        CanvasTemplate template = service.create(CANVAS_ID, "Blank", null, null);

        assertEquals(CanvasDocument.empty(), template.document());
        assertTrue(template.snapshot().nodes().isEmpty());
    }

    @Test
    void createRejectsAnUnknownSourceCanvas() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, "Starter", null, null)).errorCode());
    }

    @Test
    void instantiateRemapsNodeAndEdgeIdentifiersOntoANewCanvas() {
        canvases.store(board());
        CanvasTemplate template = service.create(CANVAS_ID, "Starter", null, null);

        CanvasTemplateService.InstantiatedCanvas instantiated = service.instantiate(template.templateId());
        Canvas created = instantiated.canvas();

        assertNotEquals(CANVAS_ID, created.id());
        assertNotEquals(template.templateId(), created.id());
        assertEquals(0, created.version());
        assertEquals(2, created.nodes().size());
        assertTrue(created.nodes().stream().noneMatch(node -> node.id().equals(SOURCE_NODE_ID)));
        CanvasEdge edge = created.edges().getFirst();
        assertTrue(created.nodes().stream().anyMatch(node -> node.id().equals(edge.sourceNodeId())));
        assertTrue(created.nodes().stream().anyMatch(node -> node.id().equals(edge.targetNodeId())));
        assertEquals("Board", instantiated.document().title());
        assertEquals(Optional.of(created), canvases.findById(created.id()));
        assertEquals(Optional.of(instantiated.document()), canvases.findByCanvasId(created.id()));
    }

    @Test
    void instantiateKeepsNodePayloadsAndIndependentRunsGetDistinctIds() {
        canvases.store(board());
        CanvasTemplate template = service.create(CANVAS_ID, "Starter", null, null);

        Canvas first = service.instantiate(template.templateId()).canvas();
        Canvas second = service.instantiate(template.templateId()).canvas();

        assertEquals(first.nodes().getFirst().data(), second.nodes().getFirst().data());
        assertNotEquals(first.id(), second.id());
        assertNotEquals(first.nodes().getFirst().id(), second.nodes().getFirst().id());
    }

    @Test
    void findAndDeleteReportAMissingTemplate() {
        assertEquals(CommunalErrorCode.NOT_FOUND,
                assertThrows(BizException.class, () -> service.find(Id.generate())).errorCode());
        assertTrue(!service.delete(Id.generate()));
    }

    @Test
    void listPaginatesByTemplateRepositoryOrder() {
        canvases.store(board());
        service.create(CANVAS_ID, "First", null, null);
        service.create(CANVAS_ID, "Second", null, null);

        assertEquals(2, service.list(PageRequest.of(0, 10)).total());
        assertEquals(1, service.list(PageRequest.of(0, 1)).items().size());
        assertTrue(service.list(PageRequest.of(0, 1)).hasNext());
    }

    private static Canvas board() {
        CanvasNode source = new CanvasNode(SOURCE_NODE_ID, "text", 1, 2, 120, 40, Map.of("content", "hello"));
        CanvasNode target = new CanvasNode(TARGET_NODE_ID, "image", 5, 6, 80, 80, Map.of());
        CanvasEdge edge = new CanvasEdge(EDGE_ID, SOURCE_NODE_ID, TARGET_NODE_ID, "connects", Map.of());
        return new Canvas(CANVAS_ID, 7, List.of(source, target), List.of(edge));
    }

    private static final class Canvases implements CanvasRepository, CanvasDocumentRepository {

        private final Map<Id, Canvas> canvases = new LinkedHashMap<>();
        private final Map<Id, CanvasDocument> documents = new LinkedHashMap<>();

        void store(Canvas canvas) {
            canvases.put(canvas.id(), canvas);
            documents.put(canvas.id(), new CanvasDocument("Board", Map.of("x", 0, "y", 0, "zoom", 1)));
        }

        void storeCanvasOnly(Canvas canvas) {
            canvases.put(canvas.id(), canvas);
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(canvases.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(canvases.values());
        }

        @Override
        public long count() {
            return canvases.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            canvases.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            canvases.remove(canvasId);
        }

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            documents.put(canvasId, document);
        }
    }

    private static final class Templates implements CanvasTemplateRepository {

        private final List<CanvasTemplate> stored = new ArrayList<>();

        @Override
        public void save(CanvasTemplate template) {
            stored.add(0, template);
        }

        @Override
        public Optional<CanvasTemplate> findById(Id templateId) {
            return stored.stream().filter(template -> template.templateId().equals(templateId)).findFirst();
        }

        @Override
        public List<CanvasTemplate> findAll(int limit, int offset) {
            return stored.subList(Math.min(offset, stored.size()), Math.min(offset + limit, stored.size()));
        }

        @Override
        public long count() {
            return stored.size();
        }

        @Override
        public boolean delete(Id templateId) {
            return stored.removeIf(template -> template.templateId().equals(templateId));
        }
    }
}
