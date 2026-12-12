package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.transfer.CanvasImportService;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.request.dto.CanvasView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
public class CanvasImportController {

    private static final String ZIP = "application/zip";

    private final CanvasImportService importService;

    public CanvasImportController(CanvasImportService importService) {
        this.importService = Validate.notNull(importService, "importService");
    }

    @Operation(summary = "从 ZIP 归档导入画布")
    @PostMapping(path = ApiRoutes.CANVAS_IMPORT, consumes = ZIP)
    public ResponseEntity<CanvasView> importArchive(@RequestBody byte[] archive) {
        CanvasImportService.ImportedCanvas imported = importService.importArchive(archive);
        return ResponseEntity
                .created(URI.create(ApiRoutes.CANVASES + "/" + imported.canvas().id().value()))
                .body(toView(imported));
    }

    private static CanvasView toView(CanvasImportService.ImportedCanvas imported) {
        CanvasDocument document = imported.document();
        return new CanvasView(imported.canvas().id().value(), document.title(), imported.canvas().version(),
                document.viewport(),
                imported.canvas().nodes().stream().map(CanvasImportController::toView).toList(),
                imported.canvas().edges().stream().map(CanvasImportController::toView).toList());
    }

    private static CanvasView.NodeView toView(CanvasNode node) {
        return new CanvasView.NodeView(node.id().value(), node.type(), node.x(), node.y(), node.width(),
                node.height(), node.data());
    }

    private static CanvasView.EdgeView toView(CanvasEdge edge) {
        return new CanvasView.EdgeView(edge.id().value(), edge.sourceNodeId().value(),
                edge.targetNodeId().value(), edge.type(), edge.data());
    }
}
