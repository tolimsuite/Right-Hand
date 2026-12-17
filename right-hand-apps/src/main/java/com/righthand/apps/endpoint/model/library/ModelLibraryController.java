package com.righthand.apps.endpoint.model.library;

import com.righthand.model.service.library.ModelLibraryService;
import com.righthand.model.service.library.ModelLibraryService.CategoryView;
import com.righthand.model.service.library.ModelLibraryService.ItemQuery;
import com.righthand.model.service.library.ModelLibraryService.ItemView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/model-library")
public class ModelLibraryController {
    private final ModelLibraryService service;

    public ModelLibraryController(ModelLibraryService service) {
        this.service = service;
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAuthority('model:library:read')")
    public PageResponse<CategoryView> listCategories(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listCategories(status, page, size), view -> view);
    }

    @PostMapping("/categories")
    @PreAuthorize("hasAuthority('model:library:manage')")
    public ResponseEntity<CategoryView> createCategory(@Valid @RequestBody SaveCategoryRequest request) {
        CategoryView view = service.createCategory(new ModelLibraryService.SaveCategoryCommand(
                request.name(), request.status(), request.sortOrder()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @PutMapping("/categories/{categoryId}")
    @PreAuthorize("hasAuthority('model:library:manage')")
    public CategoryView updateCategory(@PathVariable long categoryId, @Valid @RequestBody SaveCategoryRequest request) {
        return service.updateCategory(categoryId, new ModelLibraryService.SaveCategoryCommand(
                request.name(), request.status(), request.sortOrder()));
    }

    @DeleteMapping("/categories/{categoryId}")
    @PreAuthorize("hasAuthority('model:library:manage')")
    public ResponseEntity<Void> deleteCategory(@PathVariable long categoryId) {
        service.deleteCategory(categoryId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/items")
    @PreAuthorize("hasAuthority('model:library:read')")
    public PageResponse<ItemView> listItems(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listItems(new ItemQuery(keyword, categoryId, status, page, size)), view -> view);
    }

    @PostMapping("/items")
    @PreAuthorize("hasAuthority('model:library:manage')")
    public ResponseEntity<ItemView> createItem(@Valid @RequestBody CreateItemRequest request) {
        ItemView view = service.createItem(new ModelLibraryService.SaveItemCommand(request.modelId(),
                request.versionNo(), request.name(), request.categoryId(), request.tags(), request.status(),
                request.storagePath(), request.thumbnailPath(), request.fileSize(), request.contentHash(),
                request.metadataJson(), null));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/items/{itemId}")
    @PreAuthorize("hasAuthority('model:library:read')")
    public ItemView getItem(@PathVariable long itemId) {
        return service.getItem(itemId);
    }

    @GetMapping("/items/{itemId}/preview")
    @PreAuthorize("hasAuthority('model:library:read')")
    public ItemView previewItem(@PathVariable long itemId) {
        return service.previewItem(itemId);
    }

    @PutMapping("/items/{itemId}")
    @PreAuthorize("hasAuthority('model:library:manage')")
    public ItemView updateItem(@PathVariable long itemId, @Valid @RequestBody UpdateItemRequest request) {
        return service.updateItem(itemId, new ModelLibraryService.SaveItemCommand(request.modelId(),
                request.versionNo(), request.name(), request.categoryId(), request.tags(), request.status(),
                request.storagePath(), request.thumbnailPath(), request.fileSize(), request.contentHash(),
                request.metadataJson(), request.revision()));
    }

    @DeleteMapping("/items/{itemId}")
    @PreAuthorize("hasAuthority('model:library:manage')")
    public ResponseEntity<Void> removeItem(
            @PathVariable long itemId, @RequestParam int revision) {
        service.removeItem(itemId, revision);
        return ResponseEntity.noContent().build();
    }

    public record SaveCategoryRequest(
            @NotBlank @Size(max = 64) String name,
            @Size(max = 16) String status,
            @Min(0) Integer sortOrder) {
    }

    public record CreateItemRequest(
            @NotBlank @Size(max = 64) String modelId,
            @Positive Integer versionNo,
            @NotBlank @Size(max = 128) String name,
            @NotNull @Positive Long categoryId,
            @Size(max = 500) String tags,
            @Size(max = 16) String status,
            @NotBlank @Size(max = 1024) String storagePath,
            @Size(max = 1024) String thumbnailPath,
            @Min(0) Long fileSize,
            @NotBlank @Size(max = 64) String contentHash,
            String metadataJson) {
    }

    public record UpdateItemRequest(
            @NotBlank @Size(max = 64) String modelId,
            @Positive Integer versionNo,
            @NotBlank @Size(max = 128) String name,
            @NotNull @Positive Long categoryId,
            @Size(max = 500) String tags,
            @Size(max = 16) String status,
            @NotBlank @Size(max = 1024) String storagePath,
            @Size(max = 1024) String thumbnailPath,
            @Min(0) Long fileSize,
            @NotBlank @Size(max = 64) String contentHash,
            String metadataJson,
            @NotNull @Positive Integer revision) {
    }
}
