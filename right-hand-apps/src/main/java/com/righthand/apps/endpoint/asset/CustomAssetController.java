package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.custom.AssetCustomService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/custom-assets")
public class CustomAssetController {
    private final AssetCustomService customAssetService;
    private final IdentityService identityService;

    public CustomAssetController(AssetCustomService customAssetService, IdentityService identityService) {
        this.customAssetService = customAssetService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:read')")
    public PageResponse<AssetCustomService.CustomAssetView> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String assetType,
            @RequestParam(required = false) String keyword) {
        return PageResponse.from(
                customAssetService.list(
                        identityService.currentPrincipal(), page, size, assetType, keyword),
                view -> view);
    }

    @GetMapping("/types")
    @PreAuthorize("hasAuthority('asset:read')")
    public CustomAssetTypesResponse types() {
        return new CustomAssetTypesResponse(customAssetService.types());
    }

    @GetMapping("/{customAssetId}")
    @PreAuthorize("hasAuthority('asset:read')")
    public AssetCustomService.CustomAssetView get(@PathVariable long customAssetId) {
        return customAssetService.get(customAssetId, identityService.currentPrincipal());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('asset:custom:write')")
    public ResponseEntity<AssetCustomService.CustomAssetView> create(
            @Valid @RequestBody CreateCustomAssetRequest request) {
        AssetCustomService.CustomAssetView created = customAssetService.create(
                identityService.currentPrincipal(),
                new AssetCustomService.CreateCustomAssetCommand(
                        request.assetType(),
                        request.assetName(),
                        request.personalityDesc(),
                        request.promptText(),
                        request.imageUrl(),
                        request.assetId(),
                        request.remark(),
                        request.sortOrder()));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/custom-assets/{customAssetId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/{customAssetId}")
    @PreAuthorize("hasAuthority('asset:custom:write')")
    public AssetCustomService.CustomAssetView update(
            @PathVariable long customAssetId,
            @Valid @RequestBody UpdateCustomAssetRequest request) {
        return customAssetService.update(
                customAssetId,
                identityService.currentPrincipal(),
                new AssetCustomService.UpdateCustomAssetCommand(
                        request.assetType(),
                        request.assetName(),
                        request.personalityDesc(),
                        request.promptText(),
                        request.imageUrl(),
                        request.assetId(),
                        request.clearAssetId(),
                        request.sortOrder(),
                        request.status(),
                        request.remark()));
    }

    @DeleteMapping("/{customAssetId}")
    @PreAuthorize("hasAuthority('asset:custom:write')")
    public ResponseEntity<Void> delete(@PathVariable long customAssetId) {
        customAssetService.delete(customAssetId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    public record CreateCustomAssetRequest(
            @NotBlank @Size(max = 32) String assetType,
            @NotBlank @Size(max = 128) String assetName,
            @Size(max = 8000) String personalityDesc,
            @Size(max = 8000) String promptText,
            @Size(max = 1024) String imageUrl,
            @Positive Long assetId,
            @Size(max = 500) String remark,
            Integer sortOrder) {
    }

    public record UpdateCustomAssetRequest(
            @Size(max = 32) String assetType,
            @Size(max = 128) String assetName,
            @Size(max = 8000) String personalityDesc,
            @Size(max = 8000) String promptText,
            @Size(max = 1024) String imageUrl,
            @Positive Long assetId,
            Boolean clearAssetId,
            Integer sortOrder,
            String status,
            @Size(max = 500) String remark) {
    }

    public record CustomAssetTypesResponse(List<AssetCustomService.CustomAssetTypeOption> items) {
        public CustomAssetTypesResponse {
            items = List.copyOf(items);
        }
    }
}
