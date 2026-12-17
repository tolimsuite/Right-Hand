package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.asset.AssetContent;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import java.time.Instant;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assets")
public class AssetController {
    private final AssetService assetService;
    private final IdentityService identityService;

    public AssetController(AssetService assetService, IdentityService identityService) {
        this.assetService = assetService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AssetResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String keyword) {
        return PageResponse.from(
                assetService.searchAssets(
                        identityService.currentPrincipal(),
                        page,
                        size,
                        new AssetService.AssetFilter(kind, categoryId, tag, keyword)),
                AssetController::toResponse);
    }

    @GetMapping("/{assetId}")
    @PreAuthorize("isAuthenticated()")
    public AssetResponse get(@PathVariable long assetId) {
        return toResponse(assetService.getAsset(assetId, identityService.currentPrincipal()));
    }

    @GetMapping("/{assetId}/content")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> content(@PathVariable long assetId) {
        AssetContent content = assetService.getAssetContent(assetId, identityService.currentPrincipal());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .contentLength(content.bytes().length)
                .body(content.bytes());
    }

    @DeleteMapping("/{assetId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> delete(@PathVariable long assetId) {
        assetService.deleteAsset(assetId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{assetId}/restore")
    @PreAuthorize("isAuthenticated()")
    public AssetResponse restore(@PathVariable long assetId) {
        return toResponse(assetService.restoreAsset(assetId, identityService.currentPrincipal()));
    }

    @PostMapping("/{assetId}/purge")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> purge(@PathVariable long assetId) {
        assetService.purgeAsset(assetId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    static AssetResponse toResponse(AssetView asset) {
        return new AssetResponse(
                asset.id(),
                asset.ownerUserId(),
                asset.kind(),
                asset.url(),
                asset.sourceTaskId(),
                asset.createdAt(),
                asset.contentType(),
                asset.sizeBytes(),
                asset.sha256(),
                asset.hasLocalContent(),
                asset.categoryId(),
                asset.categoryName(),
                asset.tags(),
                asset.originalFileName(),
                asset.description(),
                asset.updatedAt(),
                asset.source());
    }

    public record AssetResponse(
            long id,
            long ownerUserId,
            String kind,
            String url,
            Long sourceTaskId,
            Instant createdAt,
            String contentType,
            Long sizeBytes,
            String sha256,
            boolean hasLocalContent,
            Long categoryId,
            String categoryName,
            List<String> tags,
            String originalFileName,
            String description,
            Instant updatedAt,
            String source) {
    }
}
