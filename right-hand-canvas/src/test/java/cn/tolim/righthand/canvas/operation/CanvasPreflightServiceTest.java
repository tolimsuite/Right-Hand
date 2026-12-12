package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class CanvasPreflightServiceTest {

    private static final long VERSION = 3;

    private final Id canvasId = Id.generate();
    private final Id nodeId = Id.generate();
    private final Id otherNodeId = Id.generate();
    private final Id edgeId = Id.generate();
    private final FakeCanvasRepository canvasRepository = new FakeCanvasRepository();
    private final CanvasPreflightService service = new CanvasPreflightService(canvasRepository);

    @Test
    void reportsOkForAValidBatchWithoutSaving() {
        canvasRepository.canvas = canvas(VERSION);

        PreflightReport report = service.assess(List.of(
                operation("element.move", nodeId, Map.of("x", 50, "y", 60)),
                operation("element.update", nodeId, Map.of("width", 200))));

        assertEquals(List.of(OpFinding.Status.OK, OpFinding.Status.OK),
                report.findings().stream().map(OpFinding::status).toList());
        assertEquals(new PreflightReport.Summary(2, 0, 0, 0), report.summary());
        assertNull(report.findings().getFirst().detail());
        assertEquals(0, canvasRepository.saves);
    }

    @Test
    void reportsVersionConflictForEveryOperation() {
        canvasRepository.canvas = canvas(VERSION + 1);

        PreflightReport report = service.assess(List.of(
                operation("element.move", nodeId, Map.of("x", 50, "y", 60)),
                operation("element.remove", otherNodeId, Map.of())));

        assertEquals(List.of(OpFinding.Status.PRECONDITION_FAILED, OpFinding.Status.PRECONDITION_FAILED),
                report.findings().stream().map(OpFinding::status).toList());
        assertEquals("canvasVersion", report.findings().getFirst().detail());
        assertEquals(new PreflightReport.Summary(0, 2, 0, 0), report.summary());
    }

    @Test
    void reportsOnlyTheOperationWithAFailedPrecondition() {
        canvasRepository.canvas = canvas(VERSION);
        OperationPreconditions stale = new OperationPreconditions(null, List.of(new FieldPrecondition("x", 99)));

        PreflightReport report = service.assess(List.of(
                operation("element.move", nodeId, Map.of("x", 50, "y", 60), stale),
                operation("element.move", otherNodeId, Map.of("x", 1, "y", 2))));

        assertEquals(OpFinding.Status.PRECONDITION_FAILED, report.findings().getFirst().status());
        assertEquals("x", report.findings().getFirst().detail());
        assertEquals(OpFinding.Status.OK, report.findings().get(1).status());
        assertEquals(new PreflightReport.Summary(1, 1, 0, 0), report.summary());
    }

    @Test
    void reportsUnknownOperationType() {
        canvasRepository.canvas = canvas(VERSION);

        PreflightReport report = service.assess(List.of(operation("layer.add", null, Map.of())));

        assertEquals(OpFinding.Status.UNKNOWN_TYPE, report.findings().getFirst().status());
        assertEquals("layer.add", report.findings().getFirst().detail());
        assertEquals(new PreflightReport.Summary(0, 0, 1, 0), report.summary());
    }

    @Test
    void reportsMalformedOperationAsInvalid() {
        canvasRepository.canvas = canvas(VERSION);

        PreflightReport report = service.assess(List.of(
                operation("element.update", null, Map.of("x", 1)),
                operation("connection.add", null, Map.of("edge", Map.of(
                        "id", Id.generate().value(),
                        "sourceNodeId", nodeId.value(),
                        "targetNodeId", Id.generate().value(),
                        "type", "arrow")))));

        assertEquals(List.of(OpFinding.Status.INVALID, OpFinding.Status.INVALID),
                report.findings().stream().map(OpFinding::status).toList());
        assertEquals("elementId", report.findings().getFirst().detail());
        assertEquals(new PreflightReport.Summary(0, 0, 0, 2), report.summary());
    }

    @Test
    void reportsAMixedBatchPerOperation() {
        canvasRepository.canvas = canvas(VERSION);
        Map<String, Object> stalePatch = new HashMap<>();
        stalePatch.put("patch", Map.of("width", 300));
        stalePatch.put("before", Map.of("width", 999));

        PreflightReport report = service.assess(List.of(
                operation("element.move", otherNodeId, Map.of("x", 1, "y", 2)),
                operation("layer.add", null, Map.of()),
                operation("element.update", nodeId, stalePatch),
                operation("connection.remove", edgeId, Map.of())));

        assertEquals(List.of(
                        OpFinding.Status.OK,
                        OpFinding.Status.UNKNOWN_TYPE,
                        OpFinding.Status.PRECONDITION_FAILED,
                        OpFinding.Status.OK),
                report.findings().stream().map(OpFinding::status).toList());
        assertEquals(new PreflightReport.Summary(2, 1, 1, 0), report.summary());
        assertEquals(0, canvasRepository.saves);
    }

    @Test
    void simulatesEarlierOperationsWhileAssessingLaterOnes() {
        canvasRepository.canvas = canvas(VERSION);

        PreflightReport report = service.assess(List.of(
                operation("element.move", nodeId, Map.of("x", 50, "y", 60)),
                operation("element.update", nodeId,
                        Map.of("patch", Map.of("x", 75), "before", Map.of("x", 50)))));

        assertEquals(List.of(OpFinding.Status.OK, OpFinding.Status.OK),
                report.findings().stream().map(OpFinding::status).toList());
    }

    @Test
    void reportsMixedBatchScopesAsInvalidWithoutLoadingTheCanvas() {
        FakeCanvasRepository untouchedRepository = new FakeCanvasRepository();
        CanvasPreflightService untouchedService = new CanvasPreflightService(untouchedRepository);

        PreflightReport report = untouchedService.assess(List.of(
                operation("element.move", nodeId, Map.of("x", 1, "y", 2)),
                operation(Id.generate(), "element.move", nodeId, Map.of("x", 1, "y", 2))));

        assertEquals(List.of(OpFinding.Status.INVALID, OpFinding.Status.INVALID),
                report.findings().stream().map(OpFinding::status).toList());
        assertEquals("canvasId", report.findings().getFirst().detail());
        assertEquals(new PreflightReport.Summary(0, 0, 0, 2), report.summary());
        assertEquals(0, untouchedRepository.finds);
    }

    @Test
    void rejectsAnEmptyBatch() {
        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH,
                assertThrows(BizException.class, () -> service.assess(List.of())).errorCode());
    }

    @Test
    void rejectsAnUnknownCanvas() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.assess(List.of(operation("element.move", nodeId, Map.of("x", 1, "y", 2)))))
                .errorCode());
    }

    private Canvas canvas(long version) {
        CanvasNode node = new CanvasNode(nodeId, "text", 10, 20, 120, 40, Map.of("content", "hello"));
        CanvasNode other = new CanvasNode(otherNodeId, "image", 30, 40, 80, 90, Map.of());
        CanvasEdge edge = new CanvasEdge(edgeId, nodeId, otherNodeId, "connects", Map.of());
        return new Canvas(canvasId, version, List.of(node, other), List.of(edge));
    }

    private Operation operation(String type, Id elementId, Map<String, Object> params) {
        return operation(type, elementId, params, null);
    }

    private Operation operation(String type, Id elementId, Map<String, Object> params,
                                OperationPreconditions preconditions) {
        return operation(canvasId, type, elementId, params, preconditions);
    }

    private Operation operation(Id targetCanvasId, String type, Id elementId, Map<String, Object> params) {
        return operation(targetCanvasId, type, elementId, params, null);
    }

    private static Operation operation(Id targetCanvasId, String type, Id elementId,
                                       Map<String, Object> params, OperationPreconditions preconditions) {
        return new Operation(Id.generate(), Id.generate(), type,
                new OperationTarget(targetCanvasId, elementId), params, preconditions,
                new MutationId("preflight-" + Id.generate().value().substring(0, 8)), VERSION);
    }

    private static final class FakeCanvasRepository implements CanvasRepository {

        private Canvas canvas;
        private int finds;
        private int saves;

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            finds++;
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
            saves++;
            this.canvas = canvas;
        }

        @Override
        public void delete(Id canvasId) {
        }
    }
}
