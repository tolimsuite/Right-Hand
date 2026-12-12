package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.transfer.AssetContentAccessService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.request.dto.AssetListView;
import cn.tolim.righthand.request.dto.AssetView;
import cn.tolim.righthand.request.dto.PresignRequest;
import cn.tolim.righthand.request.dto.PresignView;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.ASSETS)
public class AssetController {

    private static final String BYTES_UNIT = "bytes";
    private static final Duration DEFAULT_PRESIGN_TTL = Duration.ofMinutes(5);

    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;
    private final AssetContentAccessService contentAccess;
    private final Clock clock;

    @Autowired
    public AssetController(AssetRepository assetRepository, ObjectStorage objectStorage,
                           AssetContentAccessService contentAccess) {
        this(assetRepository, objectStorage, contentAccess, Clock.systemUTC());
    }

    AssetController(AssetRepository assetRepository, ObjectStorage objectStorage,
                    AssetContentAccessService contentAccess, Clock clock) {
        this.assetRepository = assetRepository;
        this.objectStorage = objectStorage;
        this.contentAccess = contentAccess;
        this.clock = clock;
    }

    @Operation(summary = "按任务查询资产列表")
    @GetMapping("/tasks/{taskId}")
    public AssetListView byTask(@PathVariable("taskId") String taskId) {
        return toView(assetRepository.findByTask(Id.of(taskId)));
    }

    @Operation(summary = "按画布查询资产列表")
    @GetMapping("/canvases/{canvasId}")
    public AssetListView byCanvas(@PathVariable("canvasId") String canvasId) {
        return toView(assetRepository.findByCanvas(Id.of(canvasId)));
    }

    @Operation(summary = "读取资产内容（支持范围请求）")
    @GetMapping("/{assetId}/content")
    public ResponseEntity<byte[]> content(@PathVariable("assetId") String assetId,
                                          @RequestHeader(name = HttpHeaders.RANGE, required = false) String range,
                                          @RequestParam(name = "share", required = false) String share,
                                          Principal principal) {
        MediaAsset asset = readableAsset(assetId, share, principal);
        if (range == null) {
            return fullContent(asset, assetId);
        }
        ByteRange slice = ByteRange.parse(range, asset.sizeBytes());
        byte[] content = objectStorage.getRange(asset.uri(), slice.start(), slice.length())
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId));
        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(contentType(asset))
                .header(HttpHeaders.ACCEPT_RANGES, BYTES_UNIT)
                .header(HttpHeaders.CONTENT_RANGE, slice.contentRange(asset.sizeBytes()))
                .body(content);
    }

    @Operation(summary = "探测资产元信息（HEAD 请求）")
    @RequestMapping(path = "/{assetId}/content", method = RequestMethod.HEAD)
    public ResponseEntity<Void> head(@PathVariable("assetId") String assetId,
                                     @RequestParam(name = "share", required = false) String share,
                                     Principal principal) {
        MediaAsset asset = readableAsset(assetId, share, principal);
        return ResponseEntity.ok()
                .contentType(contentType(asset))
                .contentLength(asset.sizeBytes())
                .header(HttpHeaders.ACCEPT_RANGES, BYTES_UNIT)
                .build();
    }

    @Operation(summary = "软删除资产")
    @DeleteMapping("/{assetId}")
    public ResponseEntity<Void> delete(@PathVariable("assetId") String assetId) {
        assetRepository.softDelete(Id.of(assetId), clock.instant());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "生成资产预签名下载地址")
    @PostMapping("/{assetId}/presign")
    public PresignView presign(@PathVariable("assetId") String assetId,
                               @Valid @RequestBody(required = false) PresignRequest request) {
        MediaAsset asset = findAsset(assetId);
        Duration ttl = request == null || request.ttlSeconds() == null
                ? DEFAULT_PRESIGN_TTL
                : Duration.ofSeconds(request.ttlSeconds());
        String url = objectStorage.presign(asset.uri(), ttl)
                .orElseThrow(() -> new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, assetId));
        return new PresignView(url);
    }

    private ResponseEntity<byte[]> fullContent(MediaAsset asset, String assetId) {
        byte[] content = objectStorage.get(asset.uri())
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId));
        return ResponseEntity.ok()
                .contentType(contentType(asset))
                .header(HttpHeaders.ACCEPT_RANGES, BYTES_UNIT)
                .body(content);
    }

    private MediaAsset readableAsset(String assetId, String share, Principal principal) {
        MediaAsset asset = findAsset(assetId);
        contentAccess.requireReadable(asset, share, authenticated(principal));
        return asset;
    }

    private static boolean authenticated(Principal principal) {
        if (principal instanceof Authentication authentication) {
            return authentication.isAuthenticated() && !(authentication instanceof AnonymousAuthenticationToken);
        }
        return principal != null;
    }

    private MediaAsset findAsset(String assetId) {
        return assetRepository.findById(Id.of(assetId))
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId));
    }

    private static MediaType contentType(MediaAsset asset) {
        return MediaType.parseMediaType(asset.mediaType());
    }

    private static AssetListView toView(List<MediaAsset> assets) {
        return new AssetListView(assets.stream().map(AssetView::of).toList());
    }
}
