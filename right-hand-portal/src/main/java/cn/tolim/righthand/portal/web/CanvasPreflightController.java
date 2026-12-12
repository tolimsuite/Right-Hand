package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.operation.CanvasPreflightService;
import cn.tolim.righthand.canvas.operation.OpFinding;
import cn.tolim.righthand.canvas.operation.PreflightReport;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.request.dto.OperationDto;
import cn.tolim.righthand.request.dto.OperationTargetDto;
import cn.tolim.righthand.request.dto.Preconditions;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CANVASES)
public class CanvasPreflightController {

    private static final String TARGET_CANVAS_ID = "target.canvasId";

    private final CanvasPreflightService preflightService;

    public CanvasPreflightController(CanvasPreflightService preflightService) {
        this.preflightService = preflightService;
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "预检操作批次并汇总问题")
    @PostMapping("/{canvasId}/operations/preflight")
    public PreflightView preflight(@PathVariable("canvasId") String canvasId,
                                   @RequestBody List<OperationDto> operations) {
        Id canvasIdValue = Id.of(canvasId);
        List<OperationDto> batch = Validate.notNull(operations, "operations");
        PreflightReport report = preflightService.assess(
                batch.stream().map(dto -> toOperation(canvasIdValue, dto)).toList());
        PreflightReport.Summary summary = report.summary();
        return new PreflightView(
                report.findings().stream().map(CanvasPreflightController::toView).toList(),
                new SummaryView(summary.ok(), summary.preconditionFailed(), summary.unknownType(),
                        summary.invalid()));
    }

    private static FindingView toView(OpFinding finding) {
        return new FindingView(finding.operationId(), finding.status().name(), finding.detail());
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
        List<FieldPrecondition> fields = preconditions.fields() == null
                ? null
                : preconditions.fields().stream()
                        .map(CanvasPreflightController::toFieldPrecondition)
                        .toList();
        return new OperationPreconditions(preconditions.snapshotHash(), fields);
    }

    private static FieldPrecondition toFieldPrecondition(
            cn.tolim.righthand.request.dto.FieldPrecondition field) {
        Validate.notNull(field, "field");
        return new FieldPrecondition(field.path(), field.expected());
    }

    public record PreflightView(List<FindingView> findings, SummaryView summary) {
    }

    public record FindingView(String operationId, String status, String detail) {
    }

    public record SummaryView(int ok, int preconditionFailed, int unknownType, int invalid) {
    }
}
