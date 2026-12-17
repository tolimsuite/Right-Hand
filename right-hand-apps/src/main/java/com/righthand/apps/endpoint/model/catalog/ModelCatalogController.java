package com.righthand.apps.endpoint.model.catalog;

import com.righthand.model.service.model.AvailableModelView;
import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import java.math.BigDecimal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/model-catalog")
public class ModelCatalogController {
    private final ModelCatalogService modelCatalogService;

    public ModelCatalogController(ModelCatalogService modelCatalogService) {
        this.modelCatalogService = modelCatalogService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('model:read')")
    public PageResponse<AvailableModelResponse> list(
            @RequestParam(required = false) String capability,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                modelCatalogService.listAvailableModels(capability, page, size),
                ModelCatalogController::toResponse);
    }

    private static AvailableModelResponse toResponse(AvailableModelView model) {
        return new AvailableModelResponse(
                model.modelCode(),
                model.displayName(),
                model.capability(),
                model.unitCost(),
                model.providerCode(),
                model.providerDisplayName(),
                model.protocol());
    }

    public record AvailableModelResponse(
            String modelCode,
            String displayName,
            String capability,
            BigDecimal unitCost,
            String providerCode,
            String providerDisplayName,
            String protocol) {
    }
}
