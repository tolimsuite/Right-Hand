package com.righthand.apps.endpoint.model.library;

import com.righthand.model.service.library.ModelLibraryService;
import com.righthand.model.service.library.ModelLibraryService.CategoryView;
import com.righthand.model.service.library.ModelLibraryService.ItemView;
import com.righthand.model.service.library.ModelLibraryService.LibraryResourceView;
import com.righthand.model.service.library.ModelLibraryService.LibraryUseView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/user/model-library")
public class UserModelLibraryController {
    private final ModelLibraryService service;

    public UserModelLibraryController(ModelLibraryService service) {
        this.service = service;
    }

    @PostMapping("/list")
    @PreAuthorize("hasAuthority('model:library:read')")
    public PageResponse<ItemView> list(@Valid @RequestBody UserListRequest request) {
        int page = request.page() == null ? 0 : request.page();
        int size = request.size() == null ? 20 : request.size();
        return PageResponse.from(service.listUserItems(new ModelLibraryService.ItemQuery(
                request.keyword(), request.categoryId(), "PUBLISHED", page, size)), view -> view);
    }

    @PostMapping("/categories")
    @PreAuthorize("hasAuthority('model:library:read')")
    public PageResponse<CategoryView> categories(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listUserCategories(page, size), view -> view);
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('model:library:read')")
    public ItemView preview(@Valid @RequestBody KeyRequest request) {
        return service.previewUserItem(request.id());
    }

    @PostMapping("/use")
    @PreAuthorize("hasAuthority('model:library:use')")
    public LibraryUseView use(@Valid @RequestBody UseRequest request) {
        return service.use(new ModelLibraryService.UseCommand(request.id(), request.contentHash(),
                request.workspaceId(), request.operationId()));
    }

    @PostMapping("/resources/read")
    @PreAuthorize("hasAuthority('model:library:use')")
    public List<LibraryResourceView> readResources(@Valid @RequestBody ResourcesRequest request) {
        return service.readResources(new ModelLibraryService.ResourceQuery(
                request.workspaceId(), request.resourceIds()));
    }

    public record UserListRequest(
            @Size(max = 100) String keyword,
            @Positive Long categoryId,
            @Min(0) Integer page,
            @Min(1) @Max(50) Integer size) {
    }

    public record KeyRequest(@NotNull @Positive Long id) {
    }

    public record UseRequest(
            @NotNull @Positive Long id,
            @Size(max = 64) String contentHash,
            @NotNull @Positive Long workspaceId,
            @NotBlank @Size(max = 64) String operationId) {
    }

    public record ResourcesRequest(
            @NotNull @Positive Long workspaceId,
            @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> resourceIds) {
    }
}
