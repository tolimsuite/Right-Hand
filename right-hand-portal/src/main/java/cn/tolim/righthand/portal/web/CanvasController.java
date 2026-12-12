package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.snapshot.SnapshotHasher;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.request.dto.CanvasCreateRequest;
import cn.tolim.righthand.request.dto.CanvasPageView;
import cn.tolim.righthand.request.dto.CanvasSummaryView;
import cn.tolim.righthand.request.dto.CanvasView;
import cn.tolim.righthand.request.dto.FieldPrecondition;
import cn.tolim.righthand.request.dto.OperationBatchView;
import cn.tolim.righthand.request.dto.OperationDto;
import cn.tolim.righthand.request.dto.OperationTargetDto;
import cn.tolim.righthand.request.dto.Preconditions;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CANVASES)
public class CanvasController {

    private static final String TARGET_CANVAS_ID = "target.canvasId";
    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final CanvasRepository canvasRepository;
    private final CanvasDocumentRepository documentRepository;
    private final CanvasOperationApplier operationApplier;
    private final SnapshotHasher snapshotHasher = new SnapshotHasher();

    public CanvasController(CanvasRepository canvasRepository, CanvasDocumentRepository documentRepository,
                           CanvasOperationApplier operationApplier) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.documentRepository = Validate.notNull(documentRepository, "documentRepository");
        this.operationApplier = Validate.notNull(operationApplier, "operationApplier");
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "创建画布")
    @PostMapping
    public ResponseEntity<CanvasView> create(@RequestBody(required = false) CanvasCreateRequest request) {
        String title = request == null ? null : request.title();
        Canvas canvas = new Canvas(Id.generate(), 0, List.of(), List.of());
        CanvasDocument document = new CanvasDocument(title, CanvasDocument.empty().viewport());
        canvasRepository.save(canvas, -1);
        documentRepository.save(canvas.id(), document, -1);
        return ResponseEntity.created(URI.create(ApiRoutes.CANVASES + "/" + canvas.id().value()))
                .body(toView(canvas, document));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "分页查询画布列表")
    @GetMapping
    public CanvasPageView list(@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                               @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        List<Canvas> canvases = canvasRepository.findAll(request.size(), (int) request.offset());
        PageResponse<Canvas> found = PageResponse.of(canvases, canvasRepository.count(), request);
        return new CanvasPageView(found.items().stream()
                .map(canvas -> new CanvasSummaryView(canvas.id().value(),
                        documentOf(canvas.id()).title(), canvas.version()))
                .toList(), found.total(), found.page(), found.size(), found.hasNext());
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "获取画布详情（支持 ETag）")
    @GetMapping("/{canvasId}")
    public ResponseEntity<CanvasView> find(@PathVariable("canvasId") String canvasId,
                                           @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false)
                                           String ifNoneMatch) {
        Id canvas = Id.of(canvasId);
        Canvas found = canvasRepository.findById(canvas)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId));
        String etag = etagOf(found);
        if (matchesNone(ifNoneMatch, etag)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }
        return ResponseEntity.ok().eTag(etag).body(toView(found, documentOf(canvas)));
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "删除画布")
    @DeleteMapping("/{canvasId}")
    public ResponseEntity<Void> delete(@PathVariable("canvasId") String canvasId) {
        canvasRepository.delete(Id.of(canvasId));
        return ResponseEntity.noContent().build();
    }

    @io.swagger.v3.oas.annotations.Operation(summary = "提交操作批次并返回执行凭据")
    @PostMapping("/{canvasId}/operations")
    public ResponseEntity<OperationBatchView> applyOperations(@PathVariable("canvasId") String canvasId,
                                                              @RequestBody List<OperationDto> operations,
                                                              Authentication authentication) {
        Id canvasIdValue = Id.of(canvasId);
        List<OperationDto> batch = Validate.notNull(operations, "operations");
        String editor = authentication == null ? null : authentication.getName();
        ApplyResult result = operationApplier.apply(batch.stream()
                .map(dto -> toOperation(canvasIdValue, dto)).toList(), editor);
        OperationBatchView view = new OperationBatchView(result.replayed(),
                result.receipts().stream().map(CanvasController::toView).toList());
        return result.replayed() ? ResponseEntity.ok(view) : ResponseEntity.accepted().body(view);
    }

    private CanvasDocument documentOf(Id canvasId) {
        return documentRepository.findByCanvasId(canvasId).orElseGet(CanvasDocument::empty);
    }

    private String etagOf(Canvas canvas) {
        return "\"" + snapshotHasher.hash(canvas) + "\"";
    }

    private static boolean matchesNone(String ifNoneMatch, String etag) {
        if (ifNoneMatch == null || ifNoneMatch.isBlank()) {
            return false;
        }
        for (String candidate : ifNoneMatch.split(",")) {
            String normalized = candidate.trim();
            if (normalized.startsWith("W/")) {
                normalized = normalized.substring(2);
            }
            if ("*".equals(normalized) || normalized.equals(etag)
                    || normalized.equals(etag.replace("\"", ""))) {
                return true;
            }
        }
        return false;
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private static CanvasView toView(Canvas canvas, CanvasDocument document) {
        return new CanvasView(canvas.id().value(), document.title(), canvas.version(), document.viewport(),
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

    private static OperationBatchView.ReceiptView toView(OperationReceipt receipt) {
        return new OperationBatchView.ReceiptView(receipt.operationId().value(),
                receipt.idempotencyKey().value(), receipt.digest(), receipt.result(),
                receipt.baseRevision(), receipt.appliedAt().toString());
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
