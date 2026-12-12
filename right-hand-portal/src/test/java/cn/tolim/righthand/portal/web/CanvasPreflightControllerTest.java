package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.operation.CanvasPreflightService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class CanvasPreflightControllerTest {

    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final Id EDGE_ID = Id.of("55555555-5555-5555-5555-555555555555");
    private static final String TASK_ID = "66666666-6666-6666-6666-666666666666";
    private static final String OPERATION_ID = "77777777-7777-7777-7777-777777777777";

    private final Fixture fixture = new Fixture();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasPreflightController(new CanvasPreflightService(fixture)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void reportsOkForAValidBatch() throws Exception {
        fixture.canvas = canvas(7);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content(batch(operation("element.move", "{\"x\":50,\"y\":60}"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.findings.length()").value(1))
                .andExpect(jsonPath("$.findings[0].operationId").value(OPERATION_ID))
                .andExpect(jsonPath("$.findings[0].status").value("OK"))
                .andExpect(jsonPath("$.summary.ok").value(1))
                .andExpect(jsonPath("$.summary.preconditionFailed").value(0))
                .andExpect(jsonPath("$.summary.unknownType").value(0))
                .andExpect(jsonPath("$.summary.invalid").value(0));
    }

    @Test
    void reportsVersionConflict() throws Exception {
        fixture.canvas = canvas(8);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content(batch(operation("element.move", "{\"x\":50,\"y\":60}"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.findings[0].status").value("PRECONDITION_FAILED"))
                .andExpect(jsonPath("$.findings[0].detail").value("canvasVersion"))
                .andExpect(jsonPath("$.summary.preconditionFailed").value(1));
    }

    @Test
    void reportsPreconditionConflict() throws Exception {
        fixture.canvas = canvas(7);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content(batch(operation("element.update",
                                "{\"patch\":{\"width\":300},\"before\":{\"width\":999}}"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.findings[0].status").value("PRECONDITION_FAILED"))
                .andExpect(jsonPath("$.findings[0].detail").value("width"));
    }

    @Test
    void reportsUnknownOperationType() throws Exception {
        fixture.canvas = canvas(7);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content(batch(operation("layer.add", "{}"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.findings[0].status").value("UNKNOWN_TYPE"))
                .andExpect(jsonPath("$.summary.unknownType").value(1));
    }

    @Test
    void reportsAMixedBatchPerOperation() throws Exception {
        fixture.canvas = canvas(7);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content(batch(
                                operation("element.move", "{\"x\":50,\"y\":60}"),
                                operation("layer.add", "{}"),
                                operation("connection.remove", "{\"expected\":{\"type\":\"arrow\"}}"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.findings[0].status").value("OK"))
                .andExpect(jsonPath("$.findings[1].status").value("UNKNOWN_TYPE"))
                .andExpect(jsonPath("$.findings[2].status").value("PRECONDITION_FAILED"))
                .andExpect(jsonPath("$.summary.ok").value(1))
                .andExpect(jsonPath("$.summary.unknownType").value(1))
                .andExpect(jsonPath("$.summary.preconditionFailed").value(1));
    }

    @Test
    void rejectsAnUnknownOperationTypeOutsideTheTypePattern() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content(batch(operation("unknown", "{}"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsATargetOfAnotherCanvas() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                [{
                                  "operationId":"%s",
                                  "taskId":"%s",
                                  "type":"element.move",
                                  "target":{"canvasId":"%s"},
                                  "params":{"x":1,"y":2},
                                  "idempotencyKey":"preflight-0001",
                                  "canvasVersion":7
                                }]
                                """.formatted(OPERATION_ID, TASK_ID, Id.generate().value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsANullBody() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnUnknownCanvas() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/operations/preflight", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content(batch(operation("element.move", "{\"x\":1,\"y\":2}"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_2004"));
    }

    private static String batch(String... operations) {
        return "[" + String.join(",", operations) + "]";
    }

    private static String operation(String type, String params) {
        String elementId = "connection.remove".equals(type) ? EDGE_ID.value() : NODE_ID.value();
        return """
                {
                  "operationId":"%s",
                  "taskId":"%s",
                  "type":"%s",
                  "target":{"canvasId":"%s","elementId":"%s"},
                  "params":%s,
                  "idempotencyKey":"preflight-%s",
                  "canvasVersion":7
                }
                """.formatted(OPERATION_ID, TASK_ID, type, CANVAS_ID.value(), elementId, params,
                Integer.toHexString(type.hashCode()));
    }

    private static Canvas canvas(long version) {
        CanvasNode node = new CanvasNode(NODE_ID, "rect", 10, 20, 120, 40, Map.of("label", "hello"));
        CanvasNode other = new CanvasNode(Id.generate(), "rect", 200, 20, 100, 50, Map.of());
        CanvasEdge edge = new CanvasEdge(EDGE_ID, NODE_ID, other.id(), "connects", Map.of());
        return new Canvas(CANVAS_ID, version, List.of(node, other), List.of(edge));
    }

    private static final class Fixture implements CanvasRepository {

        private Canvas canvas;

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
            this.canvas = canvas;
        }

        @Override
        public void delete(Id canvasId) {
            canvas = null;
        }
    }
}
