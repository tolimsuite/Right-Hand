package com.righthand.apps.endpoint.model.catalog;

import com.righthand.model.service.model.ModelConfigService;
import com.righthand.model.service.model.ModelConfigService.BusinessBindingView;
import com.righthand.model.service.model.ModelConfigService.FuncConfigView;
import com.righthand.model.service.model.ModelConfigService.UserAiConfigView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class ModelConfigController {
    private final ModelConfigService service;

    public ModelConfigController(ModelConfigService service) {
        this.service = service;
    }

    @GetMapping("/model-func-configs")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public PageResponse<FuncConfigView> listFuncConfigs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String modelType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listFuncConfigs(keyword, modelType, page, size), view -> view);
    }

    @PostMapping("/model-func-configs")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public ResponseEntity<FuncConfigView> createFuncConfig(@Valid @RequestBody SaveFuncConfigRequest request) {
        FuncConfigView view = service.createFuncConfig(new ModelConfigService.SaveFuncConfigCommand(
                request.funcName(), request.funcCode(), request.modelType(), request.generateMode(),
                request.modelIds(), request.status(), request.remark()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/model-func-configs/{funcConfigId}")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public FuncConfigView getFuncConfig(@PathVariable long funcConfigId) {
        return service.getFuncConfig(funcConfigId);
    }

    @PutMapping("/model-func-configs/{funcConfigId}")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public FuncConfigView updateFuncConfig(
            @PathVariable long funcConfigId, @Valid @RequestBody SaveFuncConfigRequest request) {
        return service.updateFuncConfig(funcConfigId, new ModelConfigService.SaveFuncConfigCommand(
                request.funcName(), request.funcCode(), request.modelType(), request.generateMode(),
                request.modelIds(), request.status(), request.remark()));
    }

    @DeleteMapping("/model-func-configs/{funcConfigId}")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public ResponseEntity<Void> deleteFuncConfig(@PathVariable long funcConfigId) {
        service.deleteFuncConfig(funcConfigId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/model-business-bindings")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public PageResponse<BusinessBindingView> listBusinessBindings(
            @RequestParam(required = false) String funcCode,
            @RequestParam(required = false) Long modelId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listBusinessBindings(funcCode, modelId, page, size), view -> view);
    }

    @PostMapping("/model-business-bindings")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public ResponseEntity<BusinessBindingView> createBusinessBinding(
            @Valid @RequestBody SaveBusinessBindingRequest request) {
        BusinessBindingView view = service.createBusinessBinding(toBindingCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/model-business-bindings/{bindingId}")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public BusinessBindingView getBusinessBinding(@PathVariable long bindingId) {
        return service.getBusinessBinding(bindingId);
    }

    @PutMapping("/model-business-bindings/{bindingId}")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public BusinessBindingView updateBusinessBinding(
            @PathVariable long bindingId, @Valid @RequestBody SaveBusinessBindingRequest request) {
        return service.updateBusinessBinding(bindingId, toBindingCommand(request));
    }

    @DeleteMapping("/model-business-bindings/{bindingId}")
    @PreAuthorize("hasAuthority('model:func-config:manage')")
    public ResponseEntity<Void> deleteBusinessBinding(@PathVariable long bindingId) {
        service.deleteBusinessBinding(bindingId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/user-ai-configs")
    @PreAuthorize("hasAuthority('model:user-config:manage')")
    public PageResponse<UserAiConfigView> listUserAiConfigs(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long providerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listUserAiConfigs(userId, providerId, page, size), view -> view);
    }

    @PostMapping("/user-ai-configs")
    @PreAuthorize("hasAuthority('model:user-config:manage')")
    public ResponseEntity<UserAiConfigView> createUserAiConfig(
            @Valid @RequestBody SaveUserAiConfigRequest request) {
        UserAiConfigView view = service.createUserAiConfig(new ModelConfigService.SaveUserAiConfigCommand(
                request.userId(), request.providerId(), request.customBaseUrl(), request.customApiKey(),
                request.enabled(), request.remark()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/user-ai-configs/{configId}")
    @PreAuthorize("hasAuthority('model:user-config:manage')")
    public UserAiConfigView getUserAiConfig(@PathVariable long configId) {
        return service.getUserAiConfig(configId);
    }

    @PutMapping("/user-ai-configs/{configId}")
    @PreAuthorize("hasAuthority('model:user-config:manage')")
    public UserAiConfigView updateUserAiConfig(
            @PathVariable long configId, @Valid @RequestBody UpdateUserAiConfigRequest request) {
        return service.updateUserAiConfig(configId, new ModelConfigService.SaveUserAiConfigCommand(
                request.userId(), request.providerId(), request.customBaseUrl(), request.customApiKey(),
                request.enabled(), request.remark()));
    }

    @DeleteMapping("/user-ai-configs/{configId}")
    @PreAuthorize("hasAuthority('model:user-config:manage')")
    public ResponseEntity<Void> deleteUserAiConfig(@PathVariable long configId) {
        service.deleteUserAiConfig(configId);
        return ResponseEntity.noContent().build();
    }

    private static ModelConfigService.SaveBusinessBindingCommand toBindingCommand(SaveBusinessBindingRequest request) {
        return new ModelConfigService.SaveBusinessBindingCommand(request.funcCode(), request.modelId(),
                request.capabilityCode(), request.defaultCapability(), request.defaultsJson(), request.sortOrder());
    }

    public record SaveFuncConfigRequest(
            @NotBlank @Size(max = 100) String funcName,
            @NotBlank @Size(max = 100) String funcCode,
            @Size(max = 32) String modelType,
            @Size(max = 32) String generateMode,
            List<@NotNull @Positive Long> modelIds,
            @Size(max = 16) String status,
            @Size(max = 500) String remark) {
    }

    public record SaveBusinessBindingRequest(
            @NotBlank @Size(max = 100) String funcCode,
            @NotNull @Positive Long modelId,
            @Size(max = 96) String capabilityCode,
            Boolean defaultCapability,
            String defaultsJson,
            @Min(0) Integer sortOrder) {
    }

    public record SaveUserAiConfigRequest(
            @NotNull @Positive Long userId,
            @NotNull @Positive Long providerId,
            @Size(max = 500) String customBaseUrl,
            @Size(max = 500) String customApiKey,
            Boolean enabled,
            @Size(max = 500) String remark) {
    }

    public record UpdateUserAiConfigRequest(
            Long userId,
            Long providerId,
            @Size(max = 500) String customBaseUrl,
            @Size(max = 500) String customApiKey,
            Boolean enabled,
            @Size(max = 500) String remark) {
    }
}
