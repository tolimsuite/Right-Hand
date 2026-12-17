package com.righthand.apps.endpoint.model.provider;

import com.righthand.identity.service.IdentityService;
import com.righthand.model.service.provider.ProviderOperationService;
import com.righthand.model.service.provider.ProviderOperationService.BalanceSnapshotOperationView;
import com.righthand.model.service.provider.ProviderOperationService.NewApiAccountView;
import com.righthand.model.service.provider.ProviderOperationService.NewApiCatalogView;
import com.righthand.model.service.provider.ProviderOperationService.NewApiImportSelection;
import com.righthand.model.service.provider.ProviderOperationService.NewApiImportView;
import com.righthand.model.service.provider.ProviderOperationService.NewApiTokenView;
import com.righthand.model.service.provider.ProviderOperationService.OperationBalanceView;
import com.righthand.model.service.provider.ProviderOperationService.OperationsCapabilitiesView;
import com.righthand.model.service.provider.ProviderOperationService.RelayCatalogView;
import com.righthand.model.service.provider.ProviderOperationService.RelayConnectionView;
import com.righthand.model.service.provider.ProviderOperationService.RelayCredentialView;
import com.righthand.model.service.provider.ProviderOperationService.RelayDisplayChange;
import com.righthand.model.service.provider.ProviderOperationService.RelayModelView;
import com.righthand.model.service.provider.ProviderOperationService.RelayUsageView;
import com.righthand.model.service.provider.ProviderOperationService.TaskOperationView;
import com.righthand.model.service.provider.ProviderOperationService.TaskQueryResult;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/model-providers/{providerId}")
public class ProviderOperationsController {
    private final ProviderOperationService service;
    private final IdentityService identityService;

    public ProviderOperationsController(ProviderOperationService service, IdentityService identityService) {
        this.service = service;
        this.identityService = identityService;
    }

    @GetMapping("/operations/capabilities")
    @PreAuthorize("hasAuthority('model:manage')")
    public OperationsCapabilitiesView capabilities(@PathVariable long providerId) {
        return service.operationsCapabilities(providerId);
    }

    @GetMapping("/operations/balance")
    @PreAuthorize("hasAuthority('model:manage')")
    public OperationBalanceView balance(
            @PathVariable long providerId,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime) {
        return service.operationsBalance(providerId, startTime, endTime);
    }

    @PostMapping("/operations/tasks")
    @PreAuthorize("hasAuthority('model:manage')")
    public TaskQueryResult tasks(
            @PathVariable long providerId, @Valid @RequestBody(required = false) TaskQueryRequest request) {
        return service.operationsTasks(providerId, request == null ? null
                : new ProviderOperationService.TaskQueryCommand(request.taskId(), request.cursor(), request.limit()));
    }

    @PostMapping("/operations/tasks/snapshot")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public TaskOperationView snapshotTask(
            @PathVariable long providerId, @Valid @RequestBody SnapshotTaskRequest request) {
        return service.snapshotTask(providerId, new ProviderOperationService.SnapshotTaskCommand(
                request.taskId(), request.modelCode(), request.status(), request.payloadJson()));
    }

    @GetMapping("/official-relay/catalog")
    @PreAuthorize("hasAuthority('model:manage')")
    public RelayCatalogView relayCatalog(@PathVariable long providerId) {
        return service.relayCatalog(providerId);
    }

    @PutMapping("/official-relay/connection")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public RelayConnectionView updateRelayConnection(
            @PathVariable long providerId, @Valid @RequestBody RelayConnectionRequest request) {
        return service.updateRelayConnection(providerId, new ProviderOperationService.RelayConnectionCommand(
                request.expectedBaseUrl(), request.baseUrl()), identityService.currentPrincipal().username());
    }

    @PutMapping("/official-relay/credential")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public RelayCredentialView saveRelayCredential(
            @PathVariable long providerId, @Valid @RequestBody RelayCredentialRequest request) {
        return service.saveRelayCredential(providerId, request.apiKey(), identityService.currentPrincipal().username());
    }

    @PostMapping("/official-relay/sync")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public RelayCatalogView syncRelay(@PathVariable long providerId) {
        return service.syncRelay(providerId, identityService.currentPrincipal().username());
    }

    @PutMapping("/official-relay/selection")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public RelayModelView changeRelaySelection(
            @PathVariable long providerId, @Valid @RequestBody RelaySelectionRequest request) {
        return service.changeRelaySelection(providerId, new ProviderOperationService.RelaySelectionCommand(
                request.modelId(), request.expectedVersion(), request.selected(),
                Boolean.TRUE.equals(request.activate())), identityService.currentPrincipal().username());
    }

    @PutMapping("/official-relay/display")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public List<RelayModelView> changeRelayDisplay(
            @PathVariable long providerId, @Valid @RequestBody RelayDisplayRequest request) {
        List<RelayDisplayChange> changes = request.changes().stream()
                .map(item -> new RelayDisplayChange(item.modelId(), item.expectedVersion(), item.displayed()))
                .toList();
        return service.changeRelayDisplay(providerId, changes, identityService.currentPrincipal().username());
    }

    @GetMapping("/official-relay/usage")
    @PreAuthorize("hasAuthority('model:manage')")
    public RelayUsageView relayUsage(@PathVariable long providerId) {
        return service.relayUsage(providerId);
    }

    @GetMapping("/newapi/account")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public NewApiAccountView newApiAccount(@PathVariable long providerId) {
        return service.newApiAccount(providerId);
    }

    @GetMapping("/newapi/tokens")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public PageResponse<NewApiTokenView> newApiTokens(
            @PathVariable long providerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.newApiTokens(providerId, page, size), view -> view);
    }

    @PostMapping("/newapi/bind-token")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public NewApiAccountView bindNewApiToken(
            @PathVariable long providerId, @Valid @RequestBody BindTokenRequest request) {
        return service.bindNewApiToken(providerId, request.tokenId(), request.group());
    }

    @GetMapping("/newapi/catalog")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public PageResponse<NewApiCatalogView> newApiCatalog(
            @PathVariable long providerId,
            @RequestParam String group,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.newApiCatalog(providerId, group, page, size), view -> view);
    }

    @PostMapping("/newapi/create-token")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public NewApiTokenView createNewApiToken(
            @PathVariable long providerId, @Valid @RequestBody CreateTokenRequest request) {
        return service.createNewApiToken(providerId, request.group());
    }

    @PostMapping("/newapi/import")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public NewApiImportView importNewApiModels(
            @PathVariable long providerId, @Valid @RequestBody NewApiImportRequest request) {
        List<NewApiImportSelection> selections = request.selections() == null ? List.of()
                : request.selections().stream().map(item -> new NewApiImportSelection(item.externalModel())).toList();
        return service.importNewApiModels(providerId, request.group(), selections,
                identityService.currentPrincipal().username());
    }

    @PostMapping("/newapi/tokens/snapshot")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public NewApiTokenView snapshotNewApiToken(
            @PathVariable long providerId, @Valid @RequestBody NewApiTokenSnapshotRequest request) {
        return service.snapshotNewApiToken(providerId, new ProviderOperationService.NewApiTokenSnapshot(
                request.upstreamTokenId(), request.name(), request.groupName(), request.status(),
                request.remainQuota(), request.usedQuota()));
    }

    @PostMapping("/newapi/catalog/snapshot")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public NewApiCatalogView snapshotNewApiCatalog(
            @PathVariable long providerId, @Valid @RequestBody NewApiCatalogSnapshotRequest request) {
        return service.snapshotNewApiCatalog(providerId, new ProviderOperationService.NewApiCatalogSnapshot(
                request.groupName(), request.externalModel(), request.displayName(), request.capability(),
                request.pricingJson()));
    }

    public record TaskQueryRequest(
            @Size(max = 128) String taskId,
            @Size(max = 64) String cursor,
            @Min(1) @Max(100) Integer limit) {
    }

    public record SnapshotTaskRequest(
            @NotBlank @Size(max = 128) String taskId,
            @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 32) String status,
            String payloadJson) {
    }

    public record RelayConnectionRequest(
            @NotBlank @Size(max = 512) String expectedBaseUrl,
            @NotBlank @Size(max = 512) String baseUrl) {
    }

    public record RelayCredentialRequest(@NotBlank @Size(max = 4096) String apiKey) {
    }

    public record RelaySelectionRequest(
            @NotNull @Positive Long modelId,
            @NotNull @Min(0) Long expectedVersion,
            @NotNull Boolean selected,
            Boolean activate) {
    }

    public record RelayDisplayRequest(
            @NotEmpty @Size(max = 2000) List<@Valid DisplayItem> changes) {
    }

    public record DisplayItem(
            @NotNull @Positive Long modelId,
            @NotNull @Min(0) Long expectedVersion,
            @NotNull Boolean displayed) {
    }

    public record BindTokenRequest(
            @NotNull @Positive Long tokenId,
            @NotBlank @Size(max = 128) String group) {
    }

    public record CreateTokenRequest(@NotBlank @Size(max = 128) String group) {
    }

    public record NewApiImportRequest(
            @NotBlank @Size(max = 128) String group,
            List<@Valid ImportSelection> selections) {
    }

    public record ImportSelection(@NotBlank @Size(max = 128) String externalModel) {
    }

    public record NewApiTokenSnapshotRequest(
            @NotNull @Positive Long upstreamTokenId,
            @Size(max = 128) String name,
            @NotBlank @Size(max = 128) String groupName,
            @NotBlank @Size(max = 24) String status,
            @Min(0) Long remainQuota,
            @Min(0) Long usedQuota) {
    }

    public record NewApiCatalogSnapshotRequest(
            @NotBlank @Size(max = 128) String groupName,
            @NotBlank @Size(max = 128) String externalModel,
            @Size(max = 128) String displayName,
            @Size(max = 32) String capability,
            String pricingJson) {
    }
}
