package com.righthand.apps.endpoint.model.catalog;

import com.righthand.model.service.model.AiModelView;
import com.righthand.model.service.model.ModelMgtService;
import com.righthand.model.service.provider.ModelProviderView;
import com.righthand.model.service.model.SaveModelCommand;
import com.righthand.model.service.provider.SaveModelProviderCommand;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping(ApiPaths.API_PATH)
public class ModelMgtController {
    private final ModelMgtService modelMgtService;

    public ModelMgtController(ModelMgtService modelMgtService) {
        this.modelMgtService = modelMgtService;
    }

    @PostMapping("/model-providers")
    @PreAuthorize("hasAuthority('model:manage')")
    public ResponseEntity<ModelProviderResponse> createProvider(
            @Valid @RequestBody SaveModelProviderRequest request) {
        ModelProviderView provider = modelMgtService.createProvider(toProviderCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{providerId}")
                .buildAndExpand(provider.id())
                .toUri();
        return ResponseEntity.created(location).body(toProviderResponse(provider));
    }

    @PutMapping("/model-providers/{providerId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ModelProviderResponse updateProvider(
            @PathVariable long providerId,
            @Valid @RequestBody SaveModelProviderRequest request) {
        return toProviderResponse(modelMgtService.updateProvider(providerId, toProviderCommand(request)));
    }

    @GetMapping("/model-providers")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<ModelProviderResponse> listProviders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                modelMgtService.listProviders(page, size),
                ModelMgtController::toProviderResponse);
    }

    @GetMapping("/model-providers/{providerId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ModelProviderResponse getProvider(@PathVariable long providerId) {
        return toProviderResponse(modelMgtService.getProvider(providerId));
    }

    @PostMapping("/models")
    @PreAuthorize("hasAuthority('model:manage')")
    public ResponseEntity<ModelResponse> createModel(@Valid @RequestBody SaveModelRequest request) {
        AiModelView model = modelMgtService.createModel(toModelCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{modelId}")
                .buildAndExpand(model.id())
                .toUri();
        return ResponseEntity.created(location).body(toModelResponse(model));
    }

    @PutMapping("/models/{modelId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ModelResponse updateModel(
            @PathVariable long modelId,
            @Valid @RequestBody SaveModelRequest request) {
        return toModelResponse(modelMgtService.updateModel(modelId, toModelCommand(request)));
    }

    @GetMapping("/models")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<ModelResponse> listModels(
            @RequestParam(required = false) String capability,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                modelMgtService.listModels(capability, page, size),
                ModelMgtController::toModelResponse);
    }

    @GetMapping("/models/{modelId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ModelResponse getModel(@PathVariable long modelId) {
        return toModelResponse(modelMgtService.getModel(modelId));
    }

    private static SaveModelProviderCommand toProviderCommand(SaveModelProviderRequest request) {
        return new SaveModelProviderCommand(
                request.code(),
                request.displayName(),
                request.protocol(),
                request.baseUrl(),
                request.apiKeyEnv(),
                request.enabled());
    }

    private static SaveModelCommand toModelCommand(SaveModelRequest request) {
        return new SaveModelCommand(
                request.providerId(),
                request.modelCode(),
                request.displayName(),
                request.capability(),
                request.unitCost(),
                request.enabled());
    }

    private static ModelProviderResponse toProviderResponse(ModelProviderView provider) {
        return new ModelProviderResponse(
                provider.id(),
                provider.code(),
                provider.displayName(),
                provider.protocol(),
                provider.baseUrl(),
                provider.apiKeyEnv(),
                provider.enabled(),
                provider.createdAt(),
                provider.updatedAt());
    }

    private static ModelResponse toModelResponse(AiModelView model) {
        return new ModelResponse(
                model.id(),
                model.providerId(),
                model.modelCode(),
                model.displayName(),
                model.capability(),
                model.unitCost(),
                model.enabled(),
                model.createdAt(),
                model.updatedAt());
    }

    public record SaveModelProviderRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 128) String displayName,
            @NotBlank @Size(max = 64) String protocol,
            @NotBlank @Size(max = 512) String baseUrl,
            @Size(max = 128) String apiKeyEnv,
            @NotNull Boolean enabled) {
    }

    public record SaveModelRequest(
            @NotNull @Positive Long providerId,
            @NotBlank @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 128) String displayName,
            @NotBlank @Size(max = 32) String capability,
            @NotNull @DecimalMin("0") @Digits(integer = 14, fraction = 4) BigDecimal unitCost,
            @NotNull Boolean enabled) {
    }

    public record ModelProviderResponse(
            long id,
            String code,
            String displayName,
            String protocol,
            String baseUrl,
            String apiKeyEnv,
            boolean enabled,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ModelResponse(
            long id,
            long providerId,
            String modelCode,
            String displayName,
            String capability,
            BigDecimal unitCost,
            boolean enabled,
            Instant createdAt,
            Instant updatedAt) {
    }
}
