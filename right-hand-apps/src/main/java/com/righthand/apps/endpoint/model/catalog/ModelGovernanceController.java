package com.righthand.apps.endpoint.model.catalog;

import com.righthand.model.service.model.ModelMigrationService;
import com.righthand.model.service.model.ModelMigrationService.MigrationPreviewView;
import com.righthand.model.service.model.ModelMigrationService.ModelImpactView;
import com.righthand.model.service.model.ModelMigrationService.ModelMigrationView;
import com.righthand.model.service.model.ModelMigrationService.ModelReferenceView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class ModelGovernanceController {
    private final ModelMigrationService service;

    public ModelGovernanceController(ModelMigrationService service) {
        this.service = service;
    }

    @GetMapping("/model-migrations")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public PageResponse<ModelMigrationView> listMigrations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listMigrations(page, size), view -> view);
    }

    @GetMapping("/model-migrations/preview")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public MigrationPreviewView preview() {
        return service.preview();
    }

    @GetMapping("/model-migrations/{migrationId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ModelMigrationView getMigration(@PathVariable long migrationId) {
        return service.getMigration(migrationId);
    }

    @PostMapping("/model-migrations")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<ModelMigrationView> migrate(@Valid @RequestBody MigrationRequest request) {
        return ResponseEntity.status(201).body(service.migrate(new ModelMigrationService.MigrationCommand(
                request.requestKey(), request.sourceModelId(), request.targetModelId())));
    }

    @PostMapping("/model-migrations/{migrationId}/rollback")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ModelMigrationView rollback(@PathVariable long migrationId) {
        return service.rollback(migrationId);
    }

    @PostMapping("/models/references")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<ModelReferenceView> references(@Valid @RequestBody ReferenceRequest request) {
        int page = request.page() == null ? 0 : request.page();
        int size = request.size() == null ? 20 : request.size();
        return PageResponse.from(service.references(new ModelMigrationService.ReferenceQueryCommand(
                request.modelIds(), request.capabilityCode(), page, size)), view -> view);
    }

    @GetMapping("/model-orchestration/models/{modelId}/impact")
    @PreAuthorize("hasAuthority('model:orchestration:manage')")
    public ModelImpactView impact(@PathVariable long modelId) {
        return service.impact(modelId);
    }

    @PostMapping("/model-orchestration/models/{modelId}/retire")
    @PreAuthorize("hasAuthority('model:orchestration:manage')")
    public ModelImpactView retire(@PathVariable long modelId, @Valid @RequestBody RetireRequest request) {
        return service.retire(modelId, new ModelMigrationService.RetireCommand(
                request.reason(), Boolean.TRUE.equals(request.force())));
    }

    public record MigrationRequest(
            @NotBlank @Size(max = 80) String requestKey,
            @NotNull @Positive Long sourceModelId,
            @NotNull @Positive Long targetModelId) {
    }

    public record ReferenceRequest(
            List<@Positive Long> modelIds,
            @Size(max = 96) String capabilityCode,
            @Min(0) Integer page,
            @Min(1) Integer size) {
    }

    public record RetireRequest(@Size(max = 500) String reason, Boolean force) {
    }
}
