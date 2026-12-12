package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.template.CanvasTemplateService;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasTemplate;
import cn.tolim.righthand.domain.canvas.CanvasTemplateRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class CanvasTemplateControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id SOURCE_CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id FIRST_NODE_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id SECOND_NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");

    private final MutableClock clock = new MutableClock(NOW);
    private final Canvases canvases = new Canvases();
    private final Documents documents = new Documents();
    private final Templates templates = new Templates();
    private final CanvasTemplateService templateService = new CanvasTemplateService(canvases, documents, templates,
            clock);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasTemplateController(templateService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createReturns201WithTheSnapshotSummaryAndItsLocation() throws Exception {
        seedSourceCanvas();

        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"sourceCanvasId":"%s","name":"Starter","description":"A start","category":"flow"}
                                """.formatted(SOURCE_CANVAS_ID.value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Starter"))
                .andExpect(jsonPath("$.description").value("A start"))
                .andExpect(jsonPath("$.category").value("flow"))
                .andExpect(jsonPath("$.documentTitle").value("Source"))
                .andExpect(jsonPath("$.nodeCount").value(2))
                .andExpect(jsonPath("$.edgeCount").value(1))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andReturn();

        String templateId = JsonPath.read(result.getResponse().getContentAsString(), "$.templateId");
        assertEquals("/apis/right-hand.tolim.cn/v1/canvas-templates/" + templateId, result.getResponse().getHeader("Location"));
        assertEquals(Id.of(templateId), templates.stored.get(0).snapshot().id());
        assertEquals(0, templates.stored.get(0).snapshot().version());
    }

    @Test
    void createFallsBackToAnEmptyDocumentWhenTheSourceHasNone() throws Exception {
        canvases.store(new Canvas(SOURCE_CANVAS_ID, 0, List.of(), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"sourceCanvasId":"%s","name":"Blank"}
                                """.formatted(SOURCE_CANVAS_ID.value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentTitle").doesNotExist())
                .andExpect(jsonPath("$.nodeCount").value(0));
    }

    @Test
    void createRejectsUnknownCanvasesAndMalformedNames() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"sourceCanvasId":"%s","name":"Starter"}
                                """.formatted(Id.generate().value())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));

        seedSourceCanvas();
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates")
                        .contentType(APPLICATION_JSON)
                        .content("{\"sourceCanvasId\":\"" + SOURCE_CANVAS_ID.value() + "\",\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"sourceCanvasId":"%s","name":"%s"}
                                """.formatted(SOURCE_CANVAS_ID.value(), "n".repeat(121))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"sourceCanvasId":"%s","name":"Starter","description":"%s"}
                                """.formatted(SOURCE_CANVAS_ID.value(), "d".repeat(2001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void listReturnsTemplatesNewestFirstWithPageMetadata() throws Exception {
        seedSourceCanvas();
        templateService.create(SOURCE_CANVAS_ID, "First", null, null);
        clock.advance(Duration.ofSeconds(1));
        templateService.create(SOURCE_CANVAS_ID, "Second", null, null);
        clock.advance(Duration.ofSeconds(1));
        templateService.create(SOURCE_CANVAS_ID, "Third", null, null);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvas-templates").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].name").value("Third"))
                .andExpect(jsonPath("$.items[1].name").value("Second"));
    }

    @Test
    void listRejectsAnUnparsablePage() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvas-templates").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void findReturnsTheTemplateAnd404ForUnknownIds() throws Exception {
        seedSourceCanvas();
        CanvasTemplate template = templateService.create(SOURCE_CANVAS_ID, "Starter", null, null);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvas-templates/{templateId}", template.templateId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.templateId").value(template.templateId().value()))
                .andExpect(jsonPath("$.name").value("Starter"));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvas-templates/{templateId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    @Test
    void deleteReturns204AndRemovesTheTemplate() throws Exception {
        seedSourceCanvas();
        CanvasTemplate template = templateService.create(SOURCE_CANVAS_ID, "Starter", null, null);

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/canvas-templates/{templateId}", template.templateId().value()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertFalse(templates.findById(template.templateId()).isPresent());
        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/canvas-templates/{templateId}", template.templateId().value()))
                .andExpect(status().isNoContent());
    }

    @Test
    void instantiateReturns201WithAFreshCanvasWhoseIdsAreRemapped() throws Exception {
        seedSourceCanvas();
        CanvasTemplate template = templateService.create(SOURCE_CANVAS_ID, "Starter", null, null);

        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates/{templateId}/instantiate",
                        template.templateId().value()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.title").value("Source"))
                .andExpect(jsonPath("$.viewport.zoom").value(2))
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.edges.length()").value(1))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        String canvasId = JsonPath.read(body, "$.canvasId");
        assertEquals("/apis/right-hand.tolim.cn/v1/canvases/" + canvasId, result.getResponse().getHeader("Location"));
        String firstNode = JsonPath.read(body, "$.nodes[0].id");
        String secondNode = JsonPath.read(body, "$.nodes[1].id");
        assertNotEquals(FIRST_NODE_ID.value(), firstNode);
        assertNotEquals(SECOND_NODE_ID.value(), secondNode);
        assertEquals(firstNode, JsonPath.read(body, "$.edges[0].sourceNodeId"));
        assertEquals(secondNode, JsonPath.read(body, "$.edges[0].targetNodeId"));
        assertTrue(documents.byCanvas.containsKey(Id.of(canvasId)));
    }

    @Test
    void instantiateRejectsUnknownTemplates() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvas-templates/{templateId}/instantiate", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    private void seedSourceCanvas() {
        canvases.store(new Canvas(SOURCE_CANVAS_ID, 3,
                List.of(new CanvasNode(FIRST_NODE_ID, "text_note", 1, 2, 100, 50, Map.of("label", "start")),
                        new CanvasNode(SECOND_NODE_ID, "text_note", 3, 4, 100, 50, Map.of())),
                List.of(new CanvasEdge(Id.generate(), FIRST_NODE_ID, SECOND_NODE_ID, "default", Map.of()))));
        documents.save(SOURCE_CANVAS_ID, new CanvasDocument("Source", Map.of("x", 0, "y", 0, "zoom", 2)), 3);
    }

    private static final class Canvases implements CanvasRepository {

        private final Map<Id, Canvas> stored = new LinkedHashMap<>();

        void store(Canvas canvas) {
            stored.put(canvas.id(), canvas);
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

    private static final class Documents implements CanvasDocumentRepository {

        private final Map<Id, CanvasDocument> byCanvas = new LinkedHashMap<>();

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(byCanvas.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            byCanvas.put(canvasId, document);
        }
    }

    private static final class Templates implements CanvasTemplateRepository {

        private final List<CanvasTemplate> stored = new ArrayList<>();

        @Override
        public void save(CanvasTemplate template) {
            stored.add(template);
        }

        @Override
        public Optional<CanvasTemplate> findById(Id templateId) {
            return stored.stream().filter(template -> template.templateId().equals(templateId)).findFirst();
        }

        @Override
        public List<CanvasTemplate> findAll(int limit, int offset) {
            List<CanvasTemplate> found = stored.stream()
                    .sorted(Comparator.comparing(CanvasTemplate::createdAt).reversed())
                    .toList();
            return found.subList(Math.min(offset, found.size()), Math.min(offset + limit, found.size()));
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

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
