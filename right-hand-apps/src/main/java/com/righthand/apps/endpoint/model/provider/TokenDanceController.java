package com.righthand.apps.endpoint.model.provider;

import com.righthand.model.service.tokendance.TokenDanceService;
import com.righthand.model.service.tokendance.TokenDanceService.AuthorizationView;
import com.righthand.model.service.tokendance.TokenDanceService.CatalogImportSelection;
import com.righthand.model.service.tokendance.TokenDanceService.CatalogImportView;
import com.righthand.model.service.tokendance.TokenDanceService.CatalogPreviewView;
import com.righthand.model.service.tokendance.TokenDanceService.CatalogStatusView;
import com.righthand.model.service.tokendance.TokenDanceService.CredentialStatusView;
import com.righthand.model.service.tokendance.TokenDanceService.PaymentView;
import com.righthand.model.service.tokendance.TokenDanceService.RepairPricingView;
import com.righthand.model.service.tokendance.TokenDanceService.TokenDanceBalanceView;
import com.righthand.model.service.tokendance.TokenDanceService.TokenDanceCatalogView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class TokenDanceController {
    private final TokenDanceService service;

    public TokenDanceController(TokenDanceService service) {
        this.service = service;
    }

    @PostMapping("/tokendance/providers/{providerId}/oauth/authorizations")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public AuthorizationView startAuthorization(
            @PathVariable long providerId,
            @Valid @RequestBody(required = false) StartAuthorizationRequest request) {
        return service.startAuthorization(providerId, new TokenDanceService.AuthorizationStartCommand(
                request == null ? null : request.redirectUri(), request == null ? null : request.mode()));
    }

    @PostMapping("/tokendance/providers/{providerId}/oauth/authorizations/complete")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public CredentialStatusView completeAuthorization(
            @PathVariable long providerId, @Valid @RequestBody CompleteAuthorizationRequest request) {
        return service.completeAuthorization(providerId, new TokenDanceService.CompleteAuthorizationCommand(
                request.authorizationRef(), request.authorizationCode()));
    }

    @GetMapping("/tokendance/providers/{providerId}/oauth/authorizations/{authorizationRef}")
    @PreAuthorize("hasAuthority('model:manage')")
    public AuthorizationView authorizationStatus(
            @PathVariable long providerId, @PathVariable String authorizationRef) {
        return service.authorizationStatus(providerId, authorizationRef);
    }

    @GetMapping("/tokendance/providers/{providerId}/credential")
    @PreAuthorize("hasAuthority('model:manage')")
    public CredentialStatusView credentialStatus(@PathVariable long providerId) {
        return service.credentialStatus(providerId);
    }

    @PostMapping("/tokendance/providers/{providerId}/credential/revoke")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public CredentialStatusView revokeCredential(@PathVariable long providerId) {
        return service.revokeCredential(providerId);
    }

    @GetMapping("/tokendance/providers/{providerId}/balance")
    @PreAuthorize("hasAuthority('model:manage')")
    public TokenDanceBalanceView balance(
            @PathVariable long providerId,
            @RequestParam(defaultValue = "false") boolean force) {
        return service.balance(providerId, force);
    }

    @PostMapping("/tokendance/providers/{providerId}/payments")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public PaymentView createPayment(
            @PathVariable long providerId, @Valid @RequestBody PaymentCreateRequest request) {
        return service.createPayment(providerId, new TokenDanceService.PaymentCreateCommand(
                request.amount(), request.requestHash()));
    }

    @PostMapping("/tokendance/providers/{providerId}/payments/{paymentId}/status")
    @PreAuthorize("hasAuthority('model:manage')")
    public PaymentView paymentStatus(@PathVariable long providerId, @PathVariable long paymentId) {
        return service.paymentStatus(providerId, paymentId);
    }

    @GetMapping("/tokendance/catalog")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<TokenDanceCatalogView> listCatalog(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long providerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listCatalog(keyword, providerId, page, size), view -> view);
    }

    @GetMapping("/tokendance/catalog/status")
    @PreAuthorize("hasAuthority('model:manage')")
    public CatalogStatusView catalogStatus() {
        return service.catalogStatus();
    }

    @PostMapping("/tokendance/catalog/refresh")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public CatalogStatusView refreshCatalog() {
        return service.refreshCatalog();
    }

    @GetMapping("/tokendance/catalog/{modelId}/preview")
    @PreAuthorize("hasAuthority('model:manage')")
    public CatalogPreviewView catalogPreview(
            @PathVariable String modelId,
            @RequestParam long providerId,
            @RequestParam(required = false) String protocol) {
        return service.catalogPreview(modelId, providerId, protocol);
    }

    @GetMapping("/tokendance/catalog/{modelId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public TokenDanceCatalogView catalogDetail(@PathVariable String modelId) {
        return service.catalogDetail(modelId);
    }

    @PostMapping("/tokendance/catalog/import")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public CatalogImportView importCatalog(@Valid @RequestBody CatalogImportRequest request) {
        List<CatalogImportSelection> selections = request.selections() == null ? null
                : request.selections().stream().map(item -> new CatalogImportSelection(item.externalModelId())).toList();
        return service.importCatalog(new TokenDanceService.CatalogImportCommand(
                request.providerId(), request.catalogVersion(), selections));
    }

    @PostMapping("/tokendance/catalog/{modelId}/repair-empty-pricing")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public RepairPricingView repairEmptyPricing(
            @PathVariable String modelId, @Valid @RequestBody RepairPricingRequest request) {
        return service.repairEmptyPricing(modelId, new TokenDanceService.RepairPricingCommand(
                request.providerId(), request.protocol(), request.configVersion()));
    }

    @PostMapping("/tokendance/catalog/snapshot")
    @PreAuthorize("hasAuthority('model:provider:operate')")
    public List<TokenDanceCatalogView> snapshotCatalog(@Valid @RequestBody CatalogSnapshotRequest request) {
        List<TokenDanceService.CatalogSnapshotEntry> entries = request.entries().stream()
                .map(item -> new TokenDanceService.CatalogSnapshotEntry(item.externalModelId(), item.displayName(),
                        item.capability(), item.pricingJson(), item.rawJson()))
                .toList();
        return service.snapshotCatalog(entries);
    }

    public record StartAuthorizationRequest(
            @Size(max = 500) String redirectUri,
            @Size(max = 32) String mode) {
    }

    public record CompleteAuthorizationRequest(
            @NotBlank @Size(max = 64) String authorizationRef,
            @NotBlank @Size(max = 2048) String authorizationCode) {
    }

    public record PaymentCreateRequest(
            @NotNull @Positive Integer amount,
            @NotBlank @Size(max = 64) String requestHash) {
    }

    public record CatalogImportRequest(
            @NotNull @Positive Long providerId,
            @Size(max = 64) String catalogVersion,
            List<@Valid CatalogImportSelectionRequest> selections) {
    }

    public record CatalogImportSelectionRequest(
            @NotBlank @Size(max = 128) String externalModelId) {
    }

    public record RepairPricingRequest(
            @NotNull @Positive Long providerId,
            @Size(max = 64) String protocol,
            @NotNull @Min(0) Long configVersion) {
    }

    public record CatalogSnapshotRequest(
            @NotNull @Size(min = 1, max = 1000) List<@Valid CatalogSnapshotEntryRequest> entries) {
    }

    public record CatalogSnapshotEntryRequest(
            @NotBlank @Size(max = 128) String externalModelId,
            @Size(max = 128) String displayName,
            @Size(max = 32) String capability,
            String pricingJson,
            String rawJson) {
    }
}
