package com.righthand.apps.endpoint.model.provider;

import com.righthand.model.service.provider.ModelErrorRuleService;
import com.righthand.model.service.provider.ModelErrorRuleService.ErrorCodeOption;
import com.righthand.model.service.provider.ModelErrorRuleService.ErrorRuleCacheView;
import com.righthand.model.service.provider.ModelErrorRuleService.ErrorRuleTestView;
import com.righthand.model.service.provider.ModelErrorRuleService.ErrorRuleView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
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
@RequestMapping(ApiPaths.API_PATH + "/provider-error-rules")
public class ProviderErrorRuleController {
    private final ModelErrorRuleService service;

    public ProviderErrorRuleController(ModelErrorRuleService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public PageResponse<ErrorRuleView> list(
            @RequestParam(required = false) String providerCode,
            @RequestParam(required = false) String modelCode,
            @RequestParam(required = false) String errorCode,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listRules(providerCode, modelCode, errorCode, enabled, page, size), view -> view);
    }

    @GetMapping("/{ruleId}")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ErrorRuleView get(@PathVariable long ruleId) {
        return service.getRule(ruleId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ResponseEntity<ErrorRuleView> create(@Valid @RequestBody SaveErrorRuleRequest request) {
        ErrorRuleView view = service.createRule(toCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @PutMapping("/{ruleId}")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ErrorRuleView update(@PathVariable long ruleId, @Valid @RequestBody SaveErrorRuleRequest request) {
        return service.updateRule(ruleId, toCommand(request));
    }

    @DeleteMapping("/{ruleId}")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ResponseEntity<Void> delete(@PathVariable long ruleId) {
        service.deleteRule(ruleId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{ruleId}/toggle")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ErrorRuleView toggle(@PathVariable long ruleId, @Valid @RequestBody EnabledRequest request) {
        return service.toggleRule(ruleId, Boolean.TRUE.equals(request.enabled()));
    }

    @PostMapping("/toggle")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ErrorRuleView toggleFlat(@Valid @RequestBody ToggleRequest request) {
        return service.toggleRule(request.id(), Boolean.TRUE.equals(request.enabled()));
    }

    @PostMapping("/test")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ErrorRuleTestView test(@Valid @RequestBody TestRequest request) {
        return service.testRule(new ModelErrorRuleService.TestRuleCommand(
                request.providerCode(), request.modelCode(), request.httpStatus(), request.rawMessage()));
    }

    @PostMapping("/cache/rebuild")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public ErrorRuleCacheView rebuildCache() {
        return service.rebuildCache();
    }

    @GetMapping("/error-codes")
    @PreAuthorize("hasAuthority('model:error-rule:manage')")
    public List<ErrorCodeOption> errorCodes() {
        return service.errorCodes();
    }

    private static ModelErrorRuleService.SaveErrorRuleCommand toCommand(SaveErrorRuleRequest request) {
        return new ModelErrorRuleService.SaveErrorRuleCommand(request.providerCode(), request.modelCode(),
                request.ruleName(), request.matchType(), request.matchPattern(), request.matchField(),
                request.caseSensitive(), request.errorCode(), request.userMessage(), request.priority(),
                request.enabled(), request.remark());
    }

    public record SaveErrorRuleRequest(
            @Size(max = 64) String providerCode,
            @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 128) String ruleName,
            @NotBlank @Size(max = 32) String matchType,
            @NotBlank String matchPattern,
            @Size(max = 64) String matchField,
            Boolean caseSensitive,
            @NotBlank @Size(max = 64) String errorCode,
            @Size(max = 255) String userMessage,
            @Min(0) @Max(1000000) Integer priority,
            Boolean enabled,
            @Size(max = 500) String remark) {
    }

    public record EnabledRequest(@NotNull Boolean enabled) {
    }

    public record ToggleRequest(@NotNull @Positive Long id, @NotNull Boolean enabled) {
    }

    public record TestRequest(
            @Size(max = 64) String providerCode,
            @Size(max = 128) String modelCode,
            @Min(100) @Max(599) Integer httpStatus,
            @Size(max = 65536) String rawMessage) {
    }
}
