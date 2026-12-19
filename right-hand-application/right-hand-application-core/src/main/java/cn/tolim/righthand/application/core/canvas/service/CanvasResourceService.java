package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import java.util.List;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;

public interface CanvasResourceService {
    Map<String, Object> register(CanvasRequests.ResourceRegister request, Long userId);

    Map<String, Object> prepareMetadata(CanvasRequests.ResourceMetadataPrepare request, Long userId);

    Map<String, Object> transfer(CanvasRequests.ResourceTransfer request, Long userId);

    List<UploadMetadata> inspectUploads(List<String> mediaTypes, List<MultipartFile> files);

    List<Map<String, Object>> registerUploads(
            Long workspaceId,
            List<OssUploadResponse> uploads,
            List<UploadMetadata> metadata,
            String uploadRequestId,
            String requestHash,
            Long userId);

    List<Map<String, Object>> recoverUploads(
            Long workspaceId, String uploadRequestId, String requestHash, int fileCount, Long userId);

    List<CanvasResource> requireResources(Long workspaceId, List<Long> ids, Long userId);

    record UploadMetadata(
            String mediaType,
            String mimeType,
            int pageCount,
            cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService.Metadata verifiedMetadata) {
        public UploadMetadata(String mediaType, String mimeType, int pageCount) {
            this(mediaType, mimeType, pageCount, null);
        }
    }
}
