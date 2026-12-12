package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.request.dto.ApprovalCreateRequest;
import cn.tolim.righthand.request.dto.ApprovalPageView;
import cn.tolim.righthand.request.dto.ApprovalView;
import cn.tolim.righthand.request.dto.FieldPrecondition;
import cn.tolim.righthand.request.dto.OperationDto;
import cn.tolim.righthand.request.dto.OperationTargetDto;
import cn.tolim.righthand.request.dto.Preconditions;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import cn.tolim.righthand.task.approval.ApprovalService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

// Ported from zhush-boot4-ai-parent, agent approval compare-and-set; decisions execute the parked task.
@RestController
@RequestMapping(ApiRoutes.V1 + "/approvals")
public class ApprovalController {

    private static final String BASE_PATH = ApiRoutes.V1 + "/approvals";
    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final ApprovalRepository approvalRepository;
    private final ApprovalService approvalService;
    private final ApprovalExecutionService approvalExecutionService;

    public ApprovalController(ApprovalRepository approvalRepository, ApprovalService approvalService,
                              ApprovalExecutionService approvalExecutionService) {
        this.approvalRepository = approvalRepository;
        this.approvalService = approvalService;
        this.approvalExecutionService = approvalExecutionService;
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "创建操作审批")
    @PostMapping
    public ResponseEntity<ApprovalView> create(@Valid @RequestBody ApprovalCreateRequest request) {
        List<Operation> operations = request.operations().stream().map(ApprovalController::toOperation).toList();
        OperationApproval approval = approvalService.create(Id.of(request.taskId()), operations);
        return ResponseEntity.created(URI.create(BASE_PATH + "/" + approval.approvalId().value()))
                .body(toView(approval));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "分页查询审批列表")
    @GetMapping
    public ApprovalPageView list(@RequestParam(name = "status", required = false) String status,
                                 @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                 @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageResponse<OperationApproval> found = approvalRepository.search(
                new ApprovalSearchCriteria(parseStatus(status)),
                PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                        parseNumber(size, "size", Integer::parseInt)));
        return new ApprovalPageView(found.items().stream().map(ApprovalController::toView).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "查询审批详情")
    @GetMapping("/{approvalId}")
    public ApprovalView find(@PathVariable("approvalId") String approvalId) {
        return toView(requireApproval(approvalId));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "通过审批并执行挂起任务")
    @PostMapping("/{approvalId}/approve")
    public ApprovalView approve(@PathVariable("approvalId") String approvalId, Authentication authentication) {
        return toView(approvalExecutionService.approve(Id.of(approvalId), actor(authentication)));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "拒绝审批并放弃挂起任务")
    @PostMapping("/{approvalId}/reject")
    public ApprovalView reject(@PathVariable("approvalId") String approvalId, Authentication authentication) {
        return toView(approvalExecutionService.reject(Id.of(approvalId), actor(authentication)));
    }

    private OperationApproval requireApproval(String approvalId) {
        return approvalRepository.findById(Id.of(approvalId))
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, approvalId));
    }

    private static String actor(Authentication authentication) {
        String name = authentication == null ? null : authentication.getName();
        if (name == null || name.isBlank()) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        return name;
    }

    private static ApprovalStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ApprovalStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "status");
        }
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private static Operation toOperation(OperationDto dto) {
        Validate.notNull(dto, "operation");
        OperationTarget target = toTarget(Validate.notNull(dto.target(), "target"));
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

    private static OperationTarget toTarget(OperationTargetDto target) {
        return new OperationTarget(Id.of(Validate.notBlank(target.canvasId(), "target.canvasId")),
                target.elementId() == null ? null : Id.of(target.elementId()));
    }

    private static OperationPreconditions toPreconditions(Preconditions preconditions) {
        if (preconditions == null) {
            return null;
        }
        List<cn.tolim.righthand.domain.canvas.FieldPrecondition> fields = preconditions.fields() == null
                ? null
                : preconditions.fields().stream()
                        .map(ApprovalController::toFieldPrecondition)
                        .toList();
        return new OperationPreconditions(preconditions.snapshotHash(), fields);
    }

    private static cn.tolim.righthand.domain.canvas.FieldPrecondition toFieldPrecondition(FieldPrecondition field) {
        Validate.notNull(field, "field");
        return new cn.tolim.righthand.domain.canvas.FieldPrecondition(field.path(), field.expected());
    }

    private static ApprovalView toView(OperationApproval approval) {
        return new ApprovalView(approval.approvalId().value(), approval.taskId().value(),
                approval.operationsHash(), approval.status().name(),
                approval.operations().stream().map(ApprovalController::toDto).toList(),
                approval.requestedAt().toString(),
                approval.decidedAt() == null ? null : approval.decidedAt().toString(), approval.decidedBy());
    }

    private static OperationDto toDto(Operation operation) {
        OperationTarget target = operation.target();
        return new OperationDto(operation.operationId().value(), operation.taskId().value(), operation.type(),
                new OperationTargetDto(target.canvasId().value(),
                        target.elementId() == null ? null : target.elementId().value()),
                operation.params(), toDto(operation.preconditions()),
                operation.idempotencyKey().value(), operation.canvasVersion());
    }

    private static Preconditions toDto(OperationPreconditions preconditions) {
        if (preconditions == null) {
            return null;
        }
        List<FieldPrecondition> fields = preconditions.fields() == null
                ? null
                : preconditions.fields().stream()
                        .map(field -> new FieldPrecondition(field.path(), field.expected()))
                        .toList();
        return new Preconditions(preconditions.snapshotHash(), fields);
    }
}
