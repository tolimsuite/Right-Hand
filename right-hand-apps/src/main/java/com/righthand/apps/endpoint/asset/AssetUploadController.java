package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assets")
public class AssetUploadController {
    private final AssetService assetService;
    private final IdentityService identityService;

    public AssetUploadController(AssetService assetService, IdentityService identityService) {
        this.assetService = assetService;
        this.identityService = identityService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('asset:upload')")
    public ResponseEntity<AssetController.AssetResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(required = false) String description) throws IOException {
        AssetView asset = assetService.uploadAsset(
                identityService.currentPrincipal(),
                new AssetService.UploadAssetCommand(
                        kind,
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getBytes(),
                        categoryId,
                        tags,
                        description));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/assets/{assetId}")
                .buildAndExpand(asset.id())
                .toUri();
        return ResponseEntity.created(location).body(AssetController.toResponse(asset));
    }

    @PatchMapping("/{assetId}/metadata")
    @PreAuthorize("hasAuthority('asset:write')")
    public AssetController.AssetResponse updateMetadata(
            @PathVariable long assetId,
            @Valid @RequestBody AssetMetadataRequest request) {
        return AssetController.toResponse(assetService.updateAssetMetadata(
                assetId,
                identityService.currentPrincipal(),
                new AssetService.AssetMetadataCommand(
                        request.kind(),
                        request.categoryId(),
                        request.clearCategory(),
                        request.tags(),
                        request.originalFileName(),
                        request.description())));
    }

    public record AssetMetadataRequest(
            @Size(max = 32) String kind,
            @Positive Long categoryId,
            Boolean clearCategory,
            @Size(max = 20) List<@NotBlank @Size(max = 64) String> tags,
            @Size(max = 255) String originalFileName,
            @Size(max = 1000) String description) {
    }
}
