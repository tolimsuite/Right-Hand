package cn.tolim.righthand.request.web;

import cn.tolim.righthand.canvas.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.request.api.CanvasView;
import cn.tolim.righthand.request.api.FieldPrecondition;
import cn.tolim.righthand.request.api.OperationDto;
import cn.tolim.righthand.request.api.OperationTargetDto;
import cn.tolim.righthand.request.api.Preconditions;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(ApiRoutes.CANVASES)
public class CanvasController {

    private static final String TARGET_CANVAS_ID = "target.canvasId";

    private final CanvasRepository canvasRepository;
    private final CanvasOperationApplier operationApplier;

    public CanvasController(CanvasRepository canvasRepository, CanvasOperationApplier operationApplier) {
        this.canvasRepository = canvasRepository;
        this.operationApplier = operationApplier;
    }

    @GetMapping("/{canvasId}")
    public CanvasView find(@PathVariable("canvasId") String canvasId) {
        return canvasRepository.findById(Id.of(canvasId))
                .map(CanvasController::toView)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId));
    }

    @PostMapping("/{canvasId}/operations")
    public ResponseEntity<ApiResponse<Void>> applyOperations(@PathVariable("canvasId") String canvasId,
                                                             @RequestBody List<OperationDto> operations) {
        Id canvasIdValue = Id.of(canvasId);
        List<OperationDto> batch = Validate.notNull(operations, "operations");
        operationApplier.apply(batch.stream().map(dto -> toOperation(canvasIdValue, dto)).toList());
        return ResponseEntity.accepted().body(ApiResponse.success());
    }

    private static CanvasView toView(Canvas canvas) {
        return new CanvasView(canvas.id().value(), canvas.version(),
                canvas.nodes().stream().map(CanvasController::toView).toList(),
                canvas.edges().stream().map(CanvasController::toView).toList());
    }

    private static CanvasView.NodeView toView(CanvasNode node) {
        return new CanvasView.NodeView(node.id().value(), node.type(), node.x(), node.y(), node.width(),
                node.height(), node.data());
    }

    private static CanvasView.EdgeView toView(CanvasEdge edge) {
        return new CanvasView.EdgeView(edge.id().value(), edge.sourceNodeId().value(),
                edge.targetNodeId().value(), edge.type(), edge.data());
    }

    private static Operation toOperation(Id canvasId, OperationDto dto) {
        Validate.notNull(dto, "operation");
        OperationTarget target = toTarget(canvasId, Validate.notNull(dto.target(), "target"));
        return new Operation(
                Id.of(Validate.notBlank(dto.operationId(), "operationId")),
                Id.of(Validate.notBlank(dto.taskId(), "taskId")),
                dto.type(),
                target,
                dto.params() == null ? Map.of() : dto.params(),
                toPreconditions(dto.preconditions()),
                new MutationId(Validate.notBlank(dto.idempotencyKey(), "idempotencyKey")),
                dto.canvasVersion());
    }

    private static OperationTarget toTarget(Id canvasId, OperationTargetDto target) {
        Id targetCanvasId = Id.of(Validate.notBlank(target.canvasId(), "target.canvasId"));
        Validate.isTrue(targetCanvasId.equals(canvasId), CommunalErrorCode.INVALID_ARGUMENT, TARGET_CANVAS_ID);
        return new OperationTarget(targetCanvasId, target.elementId() == null ? null : Id.of(target.elementId()));
    }

    private static OperationPreconditions toPreconditions(Preconditions preconditions) {
        if (preconditions == null) {
            return null;
        }
        List<cn.tolim.righthand.domain.canvas.FieldPrecondition> fields = preconditions.fields() == null
                ? null
                : preconditions.fields().stream()
                        .map(CanvasController::toFieldPrecondition)
                        .toList();
        return new OperationPreconditions(preconditions.snapshotHash(), fields);
    }

    private static cn.tolim.righthand.domain.canvas.FieldPrecondition toFieldPrecondition(FieldPrecondition field) {
        Validate.notNull(field, "field");
        return new cn.tolim.righthand.domain.canvas.FieldPrecondition(field.path(), field.expected());
    }
}
