package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.category.AssetCategoryService;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/asset-center")
public class AssetCenterController {
    private final AssetService assetService;
    private final AssetCategoryService categoryService;
    private final IdentityService identityService;

    public AssetCenterController(
            AssetService assetService,
            AssetCategoryService categoryService,
            IdentityService identityService) {
        this.assetService = assetService;
        this.categoryService = categoryService;
        this.identityService = identityService;
    }

    @GetMapping("/categories/tree")
    @PreAuthorize("hasAuthority('asset:read')")
    public AssetCategoryController.CategoryTreeResponse categoryTree(
            @RequestParam(required = false) String categoryType) {
        return AssetCategoryController.toTreeResponse(
                categoryService.tree(identityService.currentPrincipal(), categoryType));
    }

    @GetMapping("/assets")
    @PreAuthorize("hasAuthority('asset:read')")
    public PageResponse<AssetController.AssetResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String kind,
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

    @GetMapping("/assets/{assetId}")
    @PreAuthorize("hasAuthority('asset:read')")
    public AssetController.AssetResponse detail(@PathVariable long assetId) {
        return AssetController.toResponse(
                assetService.getAsset(assetId, identityService.currentPrincipal()));
    }
}
