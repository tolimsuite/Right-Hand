package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.request.dto.AssetView;
import cn.tolim.righthand.request.dto.UploadInitRequest;
import cn.tolim.righthand.request.dto.UploadInitView;
import cn.tolim.righthand.request.dto.UploadStatusView;
import cn.tolim.righthand.canvas.transfer.ChunkedUploadService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.UPLOADS)
public class UploadController {

    private final ChunkedUploadService uploadService;

    public UploadController(ChunkedUploadService uploadService) {
        this.uploadService = Validate.notNull(uploadService, "uploadService");
    }

    @Operation(summary = "初始化分块上传")
    @PostMapping
    public ResponseEntity<UploadInitView> init(@Valid @RequestBody UploadInitRequest request) {
        ChunkedUploadService.UploadSession session = uploadService.init(request.mediaType(), request.totalSize());
        return ResponseEntity.created(URI.create(ApiRoutes.UPLOADS + "/" + session.uploadId().value()))
                .body(new UploadInitView(session.uploadId().value(), session.chunkSizeLimit()));
    }

    @Operation(summary = "上传单个分块")
    @PutMapping(path = "/{uploadId}/chunks/{index}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<Void> putChunk(@PathVariable("uploadId") String uploadId,
                                         @PathVariable("index") String index,
                                         @RequestBody byte[] content) {
        uploadService.putChunk(uploadId, parseIndex(index), content);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "完成分块上传并生成资产")
    @PostMapping(path = "/{uploadId}/complete")
    public ResponseEntity<AssetView> complete(@PathVariable("uploadId") String uploadId) {
        MediaAsset asset = uploadService.complete(uploadId);
        return ResponseEntity.created(URI.create(ApiRoutes.ASSETS + "/" + asset.assetId().value()))
                .body(AssetView.of(asset));
    }

    @Operation(summary = "查询分块上传状态")
    @GetMapping(path = "/{uploadId}")
    public UploadStatusView status(@PathVariable("uploadId") String uploadId) {
        ChunkedUploadService.UploadStatus status = uploadService.status(uploadId);
        return new UploadStatusView(status.uploadId().value(), status.mediaType(), status.totalSize(),
                status.chunkSizeLimit(), status.receivedChunks(), status.requiredChunks());
    }

    @Operation(summary = "取消分块上传")
    @DeleteMapping(path = "/{uploadId}")
    public ResponseEntity<Void> cancel(@PathVariable("uploadId") String uploadId) {
        uploadService.cancel(uploadId);
        return ResponseEntity.noContent().build();
    }

    private static int parseIndex(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CanvasErrorCode.UPLOAD_CHUNK_INVALID, exception, raw);
        }
    }
}
