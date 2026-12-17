package com.righthand.apps.endpoint.model.provider;

import com.righthand.model.service.provider.ProviderOperationService;
import com.righthand.model.service.provider.ProviderOperationService.ProviderManagementSummaryView;
import com.righthand.model.service.provider.ProviderOperationService.ProviderStatusView;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/model-providers")
public class ProviderManagementController {
    private final ProviderOperationService service;

    public ProviderManagementController(ProviderOperationService service) {
        this.service = service;
    }

    @GetMapping("/management-summary")
    @PreAuthorize("hasAuthority('model:manage')")
    public ProviderManagementSummaryView managementSummary() {
        return service.managementSummary();
    }

    @PutMapping("/{providerId}/status")
    @PreAuthorize("hasAuthority('model:manage')")
    public ProviderStatusView changeStatus(
            @PathVariable long providerId, @Valid @RequestBody ProviderStatusRequest request) {
        return service.changeProviderStatus(providerId, Boolean.TRUE.equals(request.enabled()));
    }

    @DeleteMapping("/{providerId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ResponseEntity<Void> deleteProvider(@PathVariable long providerId) {
        service.deleteProvider(providerId);
        return ResponseEntity.noContent().build();
    }

    public record ProviderStatusRequest(@NotNull Boolean enabled) {
    }
}
