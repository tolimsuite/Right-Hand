package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.storage.AssetStorageConfigService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/asset-storage-config")
public class AssetStorageConfigController {
    private final AssetStorageConfigService storageConfigService;
    private final IdentityService identityService;

    public AssetStorageConfigController(
            AssetStorageConfigService storageConfigService, IdentityService identityService) {
        this.storageConfigService = storageConfigService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:storage:manage')")
    public AssetStorageConfigService.AssetStorageConfigView get() {
        return storageConfigService.get();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('asset:storage:manage')")
    public AssetStorageConfigService.AssetStorageConfigView update(
            @Valid @RequestBody AssetStorageConfigRequest request) {
        return storageConfigService.update(
                new AssetStorageConfigService.AssetStorageConfigCommand(
                        request.provider(),
                        request.localRoot(),
                        request.remoteBaseUrl(),
                        request.remoteToken(),
                        request.remoteAllowedHosts(),
                        request.maxUploadBytes(),
                        request.allowedContentTypes(),
                        request.downloadEnabled()),
                identityService.currentPrincipal());
    }

    @GetMapping("/local-root")
    @PreAuthorize("hasAuthority('asset:storage:manage')")
    public LocalStorageRootResponse getLocalRoot() {
        AssetStorageConfigService.AssetStorageConfigView view = storageConfigService.get();
        return new LocalStorageRootResponse(
                view.localRoot(), view.effectiveLocalRoot(), view.restartRequired());
    }

    @PutMapping("/local-root")
    @PreAuthorize("hasAuthority('asset:storage:manage')")
    public LocalStorageRootResponse updateLocalRoot(
            @Valid @RequestBody LocalStorageRootRequest request) {
        AssetStorageConfigService.AssetStorageConfigView view = storageConfigService.updateLocalRoot(
                request.localRoot(), identityService.currentPrincipal());
        return new LocalStorageRootResponse(
                view.localRoot(), view.effectiveLocalRoot(), view.restartRequired());
    }

    public record AssetStorageConfigRequest(
            @Size(max = 32) String provider,
            @Size(max = 512) String localRoot,
            @Size(max = 1024) String remoteBaseUrl,
            @Size(max = 512) String remoteToken,
            @Size(max = 50) List<@Size(max = 255) String> remoteAllowedHosts,
            @Min(1) Long maxUploadBytes,
            @Size(max = 50) List<@Size(max = 64) String> allowedContentTypes,
            Boolean downloadEnabled) {
    }

    public record LocalStorageRootRequest(@NotBlank @Size(max = 512) String localRoot) {
    }

    public record LocalStorageRootResponse(
            String localRoot, String effectiveLocalRoot, boolean restartRequired) {
    }
}
