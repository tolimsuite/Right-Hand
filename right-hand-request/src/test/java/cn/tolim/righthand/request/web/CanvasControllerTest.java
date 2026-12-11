package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.Operation;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CanvasControllerTest {

    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id SOURCE_NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final Id TARGET_NODE_ID = Id.of("44444444-4444-4444-4444-444444444444");
    private static final Id EDGE_ID = Id.of("55555555-5555-5555-5555-555555555555");
    private static final String TASK_ID = "66666666-6666-6666-6666-666666666666";

    private final InMemoryCanvasFixture fixture = new InMemoryCanvasFixture();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasController(fixture, fixture))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void findReturnsTheCanvasView() throws Exception {
        fixture.store(canvas());

        mockMvc.perform(get("/v1/canvases/{canvasId}", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.version").value(7))
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.nodes[0].id").value(SOURCE_NODE_ID.value()))
                .andExpect(jsonPath("$.nodes[0].type").value("rect"))
                .andExpect(jsonPath("$.nodes[0].x").value(10.0))
                .andExpect(jsonPath("$.nodes[0].y").value(20.0))
                .andExpect(jsonPath("$.nodes[0].width").value(100.0))
                .andExpect(jsonPath("$.nodes[0].height").value(50.0))
                .andExpect(jsonPath("$.nodes[0].data.label").value("hello"))
                .andExpect(jsonPath("$.edges[0].id").value(EDGE_ID.value()))
                .andExpect(jsonPath("$.edges[0].sourceNodeId").value(SOURCE_NODE_ID.value()))
                .andExpect(jsonPath("$.edges[0].targetNodeId").value(TARGET_NODE_ID.value()))
                .andExpect(jsonPath("$.edges[0].type").value("arrow"));
    }

    @Test
    void findUnknownCanvasReturns404() throws Exception {
        mockMvc.perform(get("/v1/canvases/{canvasId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_2004"));
    }

    @Test
    void applyOperationsMapsTheBatchToDomainOperations() throws Exception {
        mockMvc.perform(post("/v1/canvases/{canvasId}/operations", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                [{
                                  "operationId":"77777777-7777-7777-7777-777777777777",
                                  "taskId":"%s",
                                  "type":"element.update",
                                  "target":{"canvasId":"%s","elementId":"%s"},
                                  "params":{"x":12.5,"data":{"label":"renamed"}},
                                  "preconditions":{"snapshotHash":"abc123",
                                    "fields":[{"path":"data.label","expected":"hello"}]},
                                  "idempotencyKey":"mutation-0001",
                                  "canvasVersion":7
                                }]
                                """.formatted(TASK_ID, CANVAS_ID.value(), SOURCE_NODE_ID.value())))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.code").value("OK"));

        assertEquals(1, fixture.applied().size());
        Operation operation = fixture.applied().getFirst().getFirst();
        assertEquals(Id.of("77777777-7777-7777-7777-777777777777"), operation.operationId());
        assertEquals(Id.of(TASK_ID), operation.taskId());
        assertEquals("element.update", operation.type());
        assertEquals(CANVAS_ID, operation.target().canvasId());
        assertEquals(SOURCE_NODE_ID, operation.target().elementId());
        assertEquals(12.5, operation.params().get("x"));
        assertEquals("abc123", operation.preconditions().snapshotHash());
        assertEquals("data.label", operation.preconditions().fields().getFirst().path());
        assertEquals("hello", operation.preconditions().fields().getFirst().expected());
        assertEquals("mutation-0001", operation.idempotencyKey().value());
        assertEquals(7, operation.canvasVersion());
    }

    @Test
    void applyOperationsWithoutPreconditionsMapsNone() throws Exception {
        mockMvc.perform(post("/v1/canvases/{canvasId}/operations", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                [{
                                  "operationId":"77777777-7777-7777-7777-777777777777",
                                  "taskId":"%s",
                                  "type":"element.move",
                                  "target":{"canvasId":"%s"},
                                  "params":{"x":1,"y":2},
                                  "idempotencyKey":"mutation-0002",
                                  "canvasVersion":7
                                }]
                                """.formatted(TASK_ID, CANVAS_ID.value())))
                .andExpect(status().isAccepted());

        assertEquals(1, fixture.applied().size());
        assertNull(fixture.applied().getFirst().getFirst().preconditions());
    }

    @Test
    void applyOperationsRejectsANullBody() throws Exception {
        mockMvc.perform(post("/v1/canvases/{canvasId}/operations", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(fixture.applied().isEmpty());
    }

    @Test
    void applyOperationsRejectsATargetOfAnotherCanvas() throws Exception {
        mockMvc.perform(post("/v1/canvases/{canvasId}/operations", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                [{
                                  "operationId":"77777777-7777-7777-7777-777777777777",
                                  "taskId":"%s",
                                  "type":"element.move",
                                  "target":{"canvasId":"%s"},
                                  "params":{"x":1,"y":2},
                                  "idempotencyKey":"mutation-0003",
                                  "canvasVersion":7
                                }]
                                """.formatted(TASK_ID, Id.generate().value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(fixture.applied().isEmpty());
    }

    @Test
    void applyOperationsRejectsAMissingTarget() throws Exception {
        mockMvc.perform(post("/v1/canvases/{canvasId}/operations", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                [{
                                  "operationId":"77777777-7777-7777-7777-777777777777",
                                  "taskId":"%s",
                                  "type":"element.move",
                                  "params":{"x":1,"y":2},
                                  "idempotencyKey":"mutation-0004",
                                  "canvasVersion":7
                                }]
                                """.formatted(TASK_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(fixture.applied().isEmpty());
    }

    @Test
    void applyOperationsRejectsAnUnknownOperationType() throws Exception {
        mockMvc.perform(post("/v1/canvases/{canvasId}/operations", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                [{
                                  "operationId":"77777777-7777-7777-7777-777777777777",
                                  "taskId":"%s",
                                  "type":"unknown",
                                  "target":{"canvasId":"%s"},
                                  "idempotencyKey":"mutation-0005",
                                  "canvasVersion":7
                                }]
                                """.formatted(TASK_ID, CANVAS_ID.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static Canvas canvas() {
        CanvasNode source = new CanvasNode(SOURCE_NODE_ID, "rect", 10, 20, 100, 50, Map.of("label", "hello"));
        CanvasNode target = new CanvasNode(TARGET_NODE_ID, "rect", 200, 20, 100, 50, Map.of());
        CanvasEdge edge = new CanvasEdge(EDGE_ID, SOURCE_NODE_ID, TARGET_NODE_ID, "arrow", Map.of());
        return new Canvas(CANVAS_ID, 7, List.of(source, target), List.of(edge));
    }
}
