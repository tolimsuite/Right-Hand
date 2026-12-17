package com.righthand.apps.endpoint.model.catalog;

import com.righthand.model.service.model.ModelDefinitionService;
import com.righthand.model.service.model.ModelDefinitionService.CapabilityView;
import com.righthand.model.service.model.ModelDefinitionService.ModelAliasView;
import com.righthand.model.service.model.ModelDefinitionService.ModelConnectionView;
import com.righthand.model.service.model.ModelDefinitionService.ParameterPreviewView;
import com.righthand.model.service.model.ModelDefinitionService.ParameterTemplateView;
import com.righthand.model.service.model.ModelDefinitionService.ProtocolBindingView;
import com.righthand.model.service.model.ModelDefinitionService.ProtocolOptionView;
import com.righthand.model.service.model.ModelDefinitionService.RealModelGroupView;
import com.righthand.model.service.model.ModelDefinitionService.SkuCoverageView;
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
public class ModelDefinitionController {
    private final ModelDefinitionService service;

    public ModelDefinitionController(ModelDefinitionService service) {
        this.service = service;
    }

    @GetMapping("/models/{modelId}/capabilities")
    @PreAuthorize("hasAuthority('model:manage')")
    public List<CapabilityView> listCapabilities(@PathVariable long modelId) {
        return service.listCapabilities(modelId);
    }

    @PostMapping("/models/{modelId}/capabilities")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<CapabilityView> createCapability(
            @PathVariable long modelId, @Valid @RequestBody SaveCapabilityRequest request) {
        CapabilityView view = service.createCapability(modelId, new ModelDefinitionService.SaveCapabilityCommand(
                request.capabilityCode(), request.generateMode(), request.definitionJson(), request.sortOrder()));
        return created(view.id(), view);
    }

    @PutMapping("/models/{modelId}/capabilities/{capabilityId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public CapabilityView updateCapability(
            @PathVariable long modelId,
            @PathVariable long capabilityId,
            @Valid @RequestBody SaveCapabilityRequest request) {
        return service.updateCapability(modelId, capabilityId, new ModelDefinitionService.SaveCapabilityCommand(
                request.capabilityCode(), request.generateMode(), request.definitionJson(), request.sortOrder()));
    }

    @DeleteMapping("/models/{modelId}/capabilities/{capabilityId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<Void> deleteCapability(@PathVariable long modelId, @PathVariable long capabilityId) {
        service.deleteCapability(modelId, capabilityId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/models/{modelId}/protocol-bindings")
    @PreAuthorize("hasAuthority('model:manage')")
    public List<ProtocolBindingView> listProtocolBindings(@PathVariable long modelId) {
        return service.listProtocolBindings(modelId);
    }

    @PostMapping("/models/{modelId}/protocol-bindings")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<ProtocolBindingView> createProtocolBinding(
            @PathVariable long modelId, @Valid @RequestBody SaveProtocolBindingRequest request) {
        ProtocolBindingView view = service.createProtocolBinding(modelId, new ModelDefinitionService.SaveProtocolBindingCommand(
                request.capabilityCode(), request.bindingCode(), request.protocol(), request.definitionJson(), request.sortOrder()));
        return created(view.id(), view);
    }

    @PutMapping("/models/{modelId}/protocol-bindings/{bindingId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ProtocolBindingView updateProtocolBinding(
            @PathVariable long modelId,
            @PathVariable long bindingId,
            @Valid @RequestBody SaveProtocolBindingRequest request) {
        return service.updateProtocolBinding(modelId, bindingId, new ModelDefinitionService.SaveProtocolBindingCommand(
                request.capabilityCode(), request.bindingCode(), request.protocol(), request.definitionJson(), request.sortOrder()));
    }

    @DeleteMapping("/models/{modelId}/protocol-bindings/{bindingId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<Void> deleteProtocolBinding(@PathVariable long modelId, @PathVariable long bindingId) {
        service.deleteProtocolBinding(modelId, bindingId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/model-aliases")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<ModelAliasView> listAliases(
            @RequestParam(required = false) Long modelId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listAliases(modelId, page, size), view -> view);
    }

    @PostMapping("/model-aliases")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<ModelAliasView> createAlias(@Valid @RequestBody SaveAliasRequest request) {
        ModelAliasView view = service.createAlias(new ModelDefinitionService.SaveAliasCommand(
                request.legacyModelId(), request.legacyModelCode(), request.modelId(),
                request.capabilityCode(), request.bindingCode()));
        return created(view.id(), view);
    }

    @PutMapping("/model-aliases/{aliasId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ModelAliasView updateAlias(@PathVariable long aliasId, @Valid @RequestBody SaveAliasRequest request) {
        return service.updateAlias(aliasId, new ModelDefinitionService.SaveAliasCommand(
                request.legacyModelId(), request.legacyModelCode(), request.modelId(),
                request.capabilityCode(), request.bindingCode()));
    }

    @DeleteMapping("/model-aliases/{aliasId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<Void> deleteAlias(@PathVariable long aliasId) {
        service.deleteAlias(aliasId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/models/{modelId}/connections")
    @PreAuthorize("hasAuthority('model:manage')")
    public List<ModelConnectionView> listConnections(@PathVariable long modelId) {
        return service.listConnections(modelId);
    }

    @GetMapping("/models/{modelId}/connections/current")
    @PreAuthorize("hasAuthority('model:manage')")
    public ModelConnectionView currentConnection(@PathVariable long modelId) {
        return service.currentConnection(modelId);
    }

    @PostMapping("/models/{modelId}/connections")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<ModelConnectionView> createConnection(
            @PathVariable long modelId, @Valid @RequestBody SaveConnectionRequest request) {
        ModelConnectionView view = service.createConnection(modelId, new ModelDefinitionService.SaveConnectionCommand(
                request.baseUrl(), request.credentialHint(), request.credentialRef()));
        return created(view.id(), view);
    }

    @GetMapping("/model-parameter-templates")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<ParameterTemplateView> listParameterTemplates(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listParameterTemplates(page, size), view -> view);
    }

    @GetMapping("/model-parameter-templates/{templateId}")
    @PreAuthorize("hasAuthority('model:manage')")
    public ParameterTemplateView getParameterTemplate(@PathVariable long templateId) {
        return service.getParameterTemplate(templateId);
    }

    @PostMapping("/model-parameter-templates")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<ParameterTemplateView> createParameterTemplate(
            @Valid @RequestBody SaveParameterTemplateRequest request) {
        ParameterTemplateView view = service.createParameterTemplate(toTemplateCommand(request));
        return created(view.id(), view);
    }

    @PutMapping("/model-parameter-templates/{templateId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ParameterTemplateView updateParameterTemplate(
            @PathVariable long templateId, @Valid @RequestBody SaveParameterTemplateRequest request) {
        return service.updateParameterTemplate(templateId, toTemplateCommand(request));
    }

    @DeleteMapping("/model-parameter-templates/{templateId}")
    @PreAuthorize("hasAuthority('model:capability:manage')")
    public ResponseEntity<Void> deleteParameterTemplate(@PathVariable long templateId) {
        service.deleteParameterTemplate(templateId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/models/parameter-preview")
    @PreAuthorize("hasAuthority('model:manage')")
    public ParameterPreviewView previewParameters(@Valid @RequestBody ParameterPreviewRequest request) {
        return service.previewParameters(new ModelDefinitionService.ParameterPreviewCommand(
                request.templateId(), request.templateCode(), request.schemaJson(), request.parametersJson()));
    }

    @PostMapping("/models/sku-coverage")
    @PreAuthorize("hasAuthority('model:manage')")
    public SkuCoverageView skuCoverage(@Valid @RequestBody SkuCoverageRequest request) {
        return service.skuCoverage(new ModelDefinitionService.SkuCoverageCommand(
                request.modelId(), request.capabilityCodes(), request.billingRuleJson()));
    }

    @GetMapping("/models/real-model-overview")
    @PreAuthorize("hasAuthority('model:manage')")
    public PageResponse<RealModelGroupView> realModelOverview(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.realModelOverview(keyword, page, size), view -> view);
    }

    @GetMapping("/models/protocol-options")
    @PreAuthorize("hasAuthority('model:manage')")
    public List<ProtocolOptionView> protocolOptions(@RequestParam(required = false) String modelType) {
        return service.protocolOptions(modelType);
    }

    private static ModelDefinitionService.SaveParameterTemplateCommand toTemplateCommand(SaveParameterTemplateRequest request) {
        return new ModelDefinitionService.SaveParameterTemplateCommand(request.templateCode(), request.name(),
                request.capabilityCode(), request.schemaJson(), request.defaultsJson(), request.enabled());
    }

    private static <T> ResponseEntity<T> created(long id, T body) {
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(location).body(body);
    }

    public record SaveCapabilityRequest(
            @NotBlank @Size(max = 96) String capabilityCode,
            @Size(max = 64) String generateMode,
            String definitionJson,
            @Min(0) Integer sortOrder) {
    }

    public record SaveProtocolBindingRequest(
            @NotBlank @Size(max = 96) String capabilityCode,
            @NotBlank @Size(max = 96) String bindingCode,
            @NotBlank @Size(max = 96) String protocol,
            String definitionJson,
            @Min(0) Integer sortOrder) {
    }

    public record SaveAliasRequest(
            @Positive Long legacyModelId,
            @NotBlank @Size(max = 128) String legacyModelCode,
            @NotNull @Positive Long modelId,
            @Size(max = 96) String capabilityCode,
            @Size(max = 96) String bindingCode) {
    }

    public record SaveConnectionRequest(
            @NotBlank @Size(max = 1024) String baseUrl,
            @Size(max = 64) String credentialHint,
            @Size(max = 256) String credentialRef) {
    }

    public record SaveParameterTemplateRequest(
            @NotBlank @Size(max = 96) String templateCode,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 96) String capabilityCode,
            @NotBlank String schemaJson,
            String defaultsJson,
            Boolean enabled) {
    }

    public record ParameterPreviewRequest(
            @Positive Long templateId,
            @Size(max = 96) String templateCode,
            String schemaJson,
            String parametersJson) {
    }

    public record SkuCoverageRequest(
            @NotNull @Positive Long modelId,
            List<@Size(max = 96) String> capabilityCodes,
            String billingRuleJson) {
    }
}
