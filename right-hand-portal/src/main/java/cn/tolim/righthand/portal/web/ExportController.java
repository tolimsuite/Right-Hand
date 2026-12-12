package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.canvas.transfer.CanvasExportService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
public class ExportController {

    private static final MediaType ZIP = MediaType.parseMediaType("application/zip");

    private final CanvasExportService exportService;

    public ExportController(CanvasExportService exportService) {
        this.exportService = Validate.notNull(exportService, "exportService");
    }

    @Operation(summary = "导出画布为 ZIP 归档")
    @GetMapping(path = ApiRoutes.CANVASES + "/{canvasId}/export")
    public ResponseEntity<byte[]> export(@PathVariable("canvasId") String canvasId) {
        byte[] archive = exportService.export(Id.of(canvasId));
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("canvas-" + canvasId + ".zip")
                .build();
        return ResponseEntity.ok()
                .contentType(ZIP)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(archive);
    }
}
