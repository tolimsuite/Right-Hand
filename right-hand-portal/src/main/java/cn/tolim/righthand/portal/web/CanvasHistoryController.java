package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.snapshot.CanvasRestoreService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.request.dto.CanvasView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CANVASES)
public class CanvasHistoryController {

    private static final String DEFAULT_LIMIT = "20";

    private final CanvasRestoreService restoreService;
    private final CanvasDocumentRepository documentRepository;

    public CanvasHistoryController(CanvasRestoreService restoreService,
                                   CanvasDocumentRepository documentRepository) {
        this.restoreService = restoreService;
        this.documentRepository = documentRepository;
    }

    @Operation(summary = "查询画布版本历史")
    @GetMapping("/{canvasId}/history")
    public HistoryView history(@PathVariable("canvasId") String canvasId,
                               @RequestParam(name = "limit", defaultValue = DEFAULT_LIMIT) String limit) {
        CanvasRestoreService.CanvasHistory history =
                restoreService.history(Id.of(canvasId), parseNumber(limit, "limit", Integer::parseInt));
        return new HistoryView(history.canvasId().value(), history.currentVersion(),
                history.snapshots().stream()
                        .map(snapshot -> new SnapshotView(snapshot.version(), snapshot.takenAt().toString()))
                        .toList());
    }

    @Operation(summary = "恢复画布到指定版本")
    @PostMapping("/{canvasId}/history/{version}/restore")
    public CanvasView restore(@PathVariable("canvasId") String canvasId,
                              @PathVariable("version") String version) {
        Canvas restored = restoreService.restore(Id.of(canvasId), parseNumber(version, "version", Long::parseLong));
        return toView(restored);
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private CanvasView toView(Canvas canvas) {
        CanvasDocument document = documentRepository.findByCanvasId(canvas.id())
                .orElseGet(CanvasDocument::empty);
        return new CanvasView(canvas.id().value(), document.title(), canvas.version(), document.viewport(),
                canvas.nodes().stream().map(CanvasHistoryController::toView).toList(),
                canvas.edges().stream().map(CanvasHistoryController::toView).toList());
    }

    private static CanvasView.NodeView toView(CanvasNode node) {
        return new CanvasView.NodeView(node.id().value(), node.type(), node.x(), node.y(), node.width(),
                node.height(), node.data());
    }

    private static CanvasView.EdgeView toView(CanvasEdge edge) {
        return new CanvasView.EdgeView(edge.id().value(), edge.sourceNodeId().value(),
                edge.targetNodeId().value(), edge.type(), edge.data());
    }

    public record HistoryView(String canvasId, long currentVersion, List<SnapshotView> snapshots) {
    }

    public record SnapshotView(long version, String takenAt) {
    }
}
