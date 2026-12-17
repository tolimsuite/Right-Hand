package com.righthand.apps.endpoint.model.provider;

import com.righthand.model.service.tokenhub.TokenHubCatalogService;
import com.righthand.model.service.tokenhub.TokenHubEndpointView;
import com.righthand.model.service.tokenhub.TokenHubModelView;
import com.righthand.model.service.tokenhub.TokenHubSyncCommand;
import com.righthand.model.service.tokenhub.TokenHubSyncResult;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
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
@RequestMapping(ApiPaths.API_PATH + "/model-providers/{providerId}/tokenhub")
@PreAuthorize("hasAuthority('model:manage')")
public class TokenHubCatalogController {
    private final TokenHubCatalogService catalogService;

    public TokenHubCatalogController(TokenHubCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/models")
    public PageResponse<TokenHubModelView> listModels(
            @PathVariable long providerId,
            @RequestParam(required = false) String modelType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                catalogService.listModels(providerId, modelType, page, size), view -> view);
    }

    @GetMapping("/endpoints")
    public PageResponse<TokenHubEndpointView> listEndpoints(
            @PathVariable long providerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(catalogService.listEndpoints(providerId, page, size), view -> view);
    }

    @PostMapping("/models/sync")
    public TokenHubSyncResult syncModels(
            @PathVariable long providerId, @Valid @RequestBody TokenHubSyncRequest request) {
        return catalogService.syncModels(providerId, request.toCommand());
    }

    public record TokenHubSyncRequest(
            String modelType,
            @NotBlank @Size(max = 32) String capability,
            Boolean enabled,
            @DecimalMin("0") @Digits(integer = 14, fraction = 4) BigDecimal unitCost,
            List<@NotBlank @Size(max = 128) String> modelIds) {
        private TokenHubSyncCommand toCommand() {
            return new TokenHubSyncCommand(
                    modelType,
                    capability,
                    enabled == null ? true : enabled,
                    unitCost,
                    modelIds);
        }
    }
}
