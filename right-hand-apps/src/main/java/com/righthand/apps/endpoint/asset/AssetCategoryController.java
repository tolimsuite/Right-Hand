package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.category.AssetCategoryService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
@RequestMapping(ApiPaths.API_PATH + "/asset-categories")
public class AssetCategoryController {
    private final AssetCategoryService categoryService;
    private final IdentityService identityService;

    public AssetCategoryController(AssetCategoryService categoryService, IdentityService identityService) {
        this.categoryService = categoryService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:read')")
    public PageResponse<AssetCategoryService.AssetCategoryView> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String categoryType,
            @RequestParam(required = false) Long parentId,
            @RequestParam(required = false) String keyword) {
        return PageResponse.from(categoryService.listCategories(
                identityService.currentPrincipal(), page, size, categoryType, parentId, keyword),
                view -> view);
    }

    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('asset:read')")
    public CategoryTreeResponse tree(@RequestParam(required = false) String categoryType) {
        return toTreeResponse(categoryService.tree(identityService.currentPrincipal(), categoryType));
    }

    @GetMapping("/style-options")
    @PreAuthorize("hasAuthority('asset:read')")
    public StyleCategoryOptionsResponse styleOptions() {
        return new StyleCategoryOptionsResponse(
                categoryService.styleCategoryOptions(identityService.currentPrincipal()));
    }

    @GetMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('asset:read')")
    public AssetCategoryService.AssetCategoryView get(@PathVariable long categoryId) {
        return categoryService.getCategory(categoryId, identityService.currentPrincipal());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('asset:category:write')")
    public ResponseEntity<AssetCategoryService.AssetCategoryView> create(
            @Valid @RequestBody CreateCategoryRequest request) {
        AssetCategoryService.AssetCategoryView created = categoryService.createCategory(
                identityService.currentPrincipal(),
                new AssetCategoryService.CreateCategoryCommand(
                        request.parentId(),
                        request.categoryType(),
                        request.code(),
                        request.name(),
                        request.sortOrder(),
                        request.system()));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/asset-categories/{categoryId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('asset:category:write')")
    public AssetCategoryService.AssetCategoryView update(
            @PathVariable long categoryId,
            @Valid @RequestBody UpdateCategoryRequest request) {
        return categoryService.updateCategory(
                categoryId,
                identityService.currentPrincipal(),
                new AssetCategoryService.UpdateCategoryCommand(
                        request.parentId(), request.code(), request.name(), request.sortOrder()));
    }

    @DeleteMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('asset:category:write')")
    public ResponseEntity<Void> delete(@PathVariable long categoryId) {
        categoryService.deleteCategory(categoryId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    static CategoryTreeResponse toTreeResponse(List<AssetCategoryService.AssetCategoryNode> nodes) {
        return new CategoryTreeResponse(nodes, countNodes(nodes));
    }

    private static long countNodes(List<AssetCategoryService.AssetCategoryNode> nodes) {
        long count = 0;
        for (AssetCategoryService.AssetCategoryNode node : nodes) {
            count += 1 + countNodes(node.children());
        }
        return count;
    }

    public record CreateCategoryRequest(
            @NotBlank @Size(max = 128) String name,
            @Size(max = 16) String categoryType,
            @Size(max = 64) String code,
            Long parentId,
            Integer sortOrder,
            Boolean system) {
    }

    public record UpdateCategoryRequest(
            @Size(max = 128) String name,
            @Size(max = 64) String code,
            Long parentId,
            Integer sortOrder) {
    }

    public record CategoryTreeResponse(List<AssetCategoryService.AssetCategoryNode> items, long total) {
        public CategoryTreeResponse {
            items = List.copyOf(items);
        }
    }

    public record StyleCategoryOptionsResponse(List<AssetCategoryService.StyleCategoryOption> items) {
        public StyleCategoryOptionsResponse {
            items = List.copyOf(items);
        }
    }
}
