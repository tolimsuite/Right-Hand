// Ported from open-ai-canvas (MIT), backend/internal/app/cloud_agent_preflight.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.Operation;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import cn.tolim.righthand.canvas.snapshot.SnapshotHasher;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

// Dry-run of an operation batch: it reports findings without receipts, snapshots, or saves.
public final class CanvasPreflightService {

    private final CanvasRepository canvasRepository;
    private final OperationBatchValidator batchValidator =
            new OperationBatchValidator(new SnapshotHasher());

    public CanvasPreflightService(CanvasRepository canvasRepository) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
    }

    public PreflightReport assess(List<Operation> operations) {
        OperationBatchValidator.requirePresent(operations);
        Optional<String> conflict = OperationBatchValidator.batchConflict(operations);
        if (conflict.isPresent()) {
            return PreflightReport.of(uniformFindings(operations, conflict.get()));
        }
        Id canvasId = operations.getFirst().target().canvasId();
        Canvas canvas = canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
        boolean versionMatches = OperationBatchValidator.versionMatches(canvas, operations.getFirst().canvasVersion());
        List<CanvasNode> nodes = new ArrayList<>(canvas.nodes());
        List<CanvasEdge> edges = new ArrayList<>(canvas.edges());
        List<OpFinding> findings = new ArrayList<>(operations.size());
        for (Operation operation : operations) {
            findings.add(assess(operation, canvas, nodes, edges, versionMatches));
        }
        return PreflightReport.of(findings);
    }

    private OpFinding assess(Operation operation, Canvas canvas, List<CanvasNode> nodes, List<CanvasEdge> edges,
                             boolean versionMatches) {
        String operationId = operation.operationId().value();
        if (!versionMatches) {
            return new OpFinding(operationId, OpFinding.Status.PRECONDITION_FAILED, "canvasVersion");
        }
        try {
            batchValidator.verifyPreconditions(operation, canvas);
            batchValidator.applyOperation(operation, nodes, edges);
            return new OpFinding(operationId, OpFinding.Status.OK, null);
        } catch (BizException exception) {
            return new OpFinding(operationId, statusOf(exception), detailOf(exception));
        }
    }

    private static OpFinding.Status statusOf(BizException exception) {
        if (exception.errorCode() == CanvasErrorCode.PRECONDITION_FAILED) {
            return OpFinding.Status.PRECONDITION_FAILED;
        }
        if (exception.errorCode() == CanvasErrorCode.UNKNOWN_OPERATION_TYPE) {
            return OpFinding.Status.UNKNOWN_TYPE;
        }
        return OpFinding.Status.INVALID;
    }

    private static String detailOf(BizException exception) {
        return exception.arguments().isEmpty()
                ? exception.code()
                : String.valueOf(exception.arguments().getFirst());
    }

    private static List<OpFinding> uniformFindings(List<Operation> operations, String field) {
        return operations.stream()
                .map(operation -> new OpFinding(operation.operationId().value(), OpFinding.Status.INVALID, field))
                .toList();
    }
}
