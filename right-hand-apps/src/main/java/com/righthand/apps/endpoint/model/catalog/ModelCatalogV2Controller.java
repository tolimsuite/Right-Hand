package com.righthand.apps.endpoint.model.catalog;

import com.righthand.model.service.model.ModelConfigService;
import com.righthand.model.service.model.ModelConfigService.FuncModelView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/model-catalog")
public class ModelCatalogV2Controller {
    private final ModelConfigService service;

    public ModelCatalogV2Controller(ModelConfigService service) {
        this.service = service;
    }

    @GetMapping("/list-by-func")
    @PreAuthorize("hasAuthority('model:read')")
    public PageResponse<FuncModelView> listByFunc(
            @RequestParam @NotBlank String funcCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listModelsByFunc(funcCode, page, size), view -> view);
    }
}
