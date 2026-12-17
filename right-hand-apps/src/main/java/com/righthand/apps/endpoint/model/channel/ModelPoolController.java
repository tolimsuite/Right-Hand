package com.righthand.apps.endpoint.model.channel;

import com.righthand.model.service.channel.ModelPoolService;
import com.righthand.model.service.channel.ModelPoolService.ModelPoolView;
import com.righthand.model.service.channel.ModelPoolService.PoolBindingChangeView;
import com.righthand.model.service.channel.ModelPoolService.PoolBindingQueryCommand;
import com.righthand.model.service.channel.ModelPoolService.PoolBindingSnapshotView;
import com.righthand.model.service.channel.ModelPoolService.PoolRemovalPreviewView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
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
import java.net.URI;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class ModelPoolController {
    private final ModelPoolService service;

    public ModelPoolController(ModelPoolService service) {
        this.service = service;
    }

    @GetMapping("/model-pools")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<ModelPoolView> listPools(
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) Long modelId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listPools(enabled, modelId, page, size), view -> view);
    }

    @PostMapping("/model-pools")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<ModelPoolView> createPool(@Valid @RequestBody SavePoolRequest request) {
        ModelPoolView view = service.createPool(toCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/model-pools/{poolId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ModelPoolView getPool(@PathVariable long poolId) {
        return service.getPool(poolId);
    }

    @PutMapping("/model-pools/{poolId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ModelPoolView updatePool(@PathVariable long poolId, @Valid @RequestBody SavePoolRequest request) {
        return service.updatePool(poolId, toCommand(request));
    }

    @PutMapping("/model-pools/{poolId}/status")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ModelPoolView changePoolStatus(@PathVariable long poolId, @Valid @RequestBody EnabledRequest request) {
        return service.changePoolStatus(poolId, Boolean.TRUE.equals(request.enabled()));
    }

    @DeleteMapping("/model-pools/{poolId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<Void> deletePool(@PathVariable long poolId) {
        service.deletePool(poolId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/model-pool-bindings/query")
    @PreAuthorize("hasAuthority('model:manage')")
    public PoolBindingSnapshotView queryBindings(@RequestBody(required = false) PoolBindingQueryRequest request) {
        return service.queryBindings(new PoolBindingQueryCommand(request == null ? null : request.modelIds()));
    }

    @PostMapping("/model-pool-bindings/bind")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public PoolBindingChangeView bind(@Valid @RequestBody PoolBindingChangeRequest request) {
        return service.bind(toChangeCommand(request));
    }

    @PostMapping("/model-pool-bindings/unbind")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public PoolBindingChangeView unbind(@Valid @RequestBody PoolBindingChangeRequest request) {
        return service.unbind(toChangeCommand(request));
    }

    @PostMapping("/model-pool-bindings/removal-preview")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public PoolRemovalPreviewView removalPreview(@Valid @RequestBody PoolBindingChangeRequest request) {
        return service.removalPreview(toChangeCommand(request));
    }

    private static ModelPoolService.SavePoolCommand toCommand(SavePoolRequest request) {
        return new ModelPoolService.SavePoolCommand(request.code(), request.name(), request.description(),
                request.enabled(), request.sortOrder());
    }

    private static ModelPoolService.BindingChangeCommand toChangeCommand(PoolBindingChangeRequest request) {
        return new ModelPoolService.BindingChangeCommand(request.modelIds(), request.poolIds());
    }

    public record SavePoolRequest(
            @NotBlank @Size(max = 96) String code,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 500) String description,
            Boolean enabled,
            @Min(0) Integer sortOrder) {
    }

    public record EnabledRequest(@NotNull Boolean enabled) {
    }

    public record PoolBindingQueryRequest(List<@Positive Long> modelIds) {
    }

    public record PoolBindingChangeRequest(
            @NotEmpty(message = "modelIds must not be empty") List<@NotNull @Positive Long> modelIds,
            @NotEmpty(message = "poolIds must not be empty") List<@NotNull @Positive Long> poolIds) {
    }
}
