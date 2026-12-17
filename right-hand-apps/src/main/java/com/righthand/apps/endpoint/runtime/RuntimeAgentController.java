package com.righthand.apps.endpoint.runtime;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.runtime.service.RuntimeAgentMgtService;
import com.righthand.runtime.service.RuntimeAgentPayload;
import com.righthand.runtime.service.RuntimeGovernanceService;
import com.righthand.runtime.service.RuntimeViews;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.skill.service.skill.SkillLifecycleViews;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
public class RuntimeAgentController {
    private final RuntimeAgentMgtService runtimeAgentService;
    private final RuntimeGovernanceService runtimeGovernanceService;
    private final IdentityService identityService;

    public RuntimeAgentController(
            RuntimeAgentMgtService runtimeAgentService,
            RuntimeGovernanceService runtimeGovernanceService,
            IdentityService identityService) {
        this.runtimeAgentService = runtimeAgentService;
        this.runtimeGovernanceService = runtimeGovernanceService;
        this.identityService = identityService;
    }

    @PostMapping("/runtime-agents")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public ResponseEntity<RuntimeViews.RuntimeAgentView> createAgent(
            @Valid @RequestBody CreateRuntimeAgentRequest request) {
        RuntimeViews.RuntimeAgentView agent = runtimeAgentService.createAgent(
                request.agentCode(), request.name(), request.description(),
                request.iconUrl(), request.visibility(), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/runtime-agents/{agentId}")
                .buildAndExpand(agent.id())
                .toUri();
        return ResponseEntity.created(location).body(agent);
    }

    @GetMapping("/runtime-agents")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeAgentView> listAgents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean includeDeleted,
            @RequestParam(required = false) Long ownerUserId) {
        return PageResponse.from(
                runtimeAgentService.listAgents(
                        page, size, keyword, status, includeDeleted, ownerUserId),
                view -> view);
    }

    @GetMapping("/runtime-agents/{agentId}")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeAgentView getAgent(@PathVariable long agentId) {
        return runtimeAgentService.getAgent(agentId);
    }

    @PatchMapping("/runtime-agents/{agentId}/identity")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeAgentView updateIdentity(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentIdentityRequest request) {
        return runtimeAgentService.updateIdentity(
                agentId, request.name(), request.description(), request.iconUrl(),
                request.visibility(), identityService.currentPrincipal(), false);
    }

    @PostMapping("/runtime-agents/{agentId}/status")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeAgentView updateStatus(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentStatusRequest request) {
        return runtimeAgentService.updateStatus(
                agentId, request.status(), identityService.currentPrincipal(), false);
    }

    @DeleteMapping("/runtime-agents/{agentId}")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public ResponseEntity<Void> removeAgent(@PathVariable long agentId) {
        runtimeAgentService.removeAgent(
                agentId, identityService.currentPrincipal(), false);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/runtime-agents/{agentId}/restore")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeAgentView restoreAgent(@PathVariable long agentId) {
        return runtimeAgentService.restoreAgent(agentId);
    }

    @GetMapping("/runtime-agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeAgentDraftView getDraft(
            @PathVariable long agentId, @RequestParam(required = false) Long baseVersionId) {
        return runtimeAgentService.getDraft(
                agentId, baseVersionId, identityService.currentPrincipal(), false);
    }

    @PostMapping("/runtime-agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeAgentDraftView createDraft(
            @PathVariable long agentId, @RequestParam(required = false) Long baseVersionId) {
        return runtimeAgentService.createDraft(
                agentId, baseVersionId, identityService.currentPrincipal(), false);
    }

    @PutMapping("/runtime-agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeAgentDraftView saveDraft(
            @PathVariable long agentId,
            @RequestParam(required = false) Long baseVersionId,
            @RequestParam(required = false) String expectedDigest,
            @Valid @RequestBody RuntimeAgentDraftPayloadRequest request) {
        return runtimeAgentService.saveDraft(
                agentId, request.toPayload(), baseVersionId, expectedDigest,
                identityService.currentPrincipal(), false);
    }

    @PostMapping("/runtime-agents/{agentId}/draft/validate")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeValidationView validateDraft(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentDraftPayloadRequest request) {
        return runtimeAgentService.validateDraft(
                agentId, request.toPayload(), identityService.currentPrincipal(), false);
    }

    @DeleteMapping("/runtime-agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public ResponseEntity<Void> discardDraft(@PathVariable long agentId) {
        runtimeAgentService.discardDraft(
                agentId, identityService.currentPrincipal(), false);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/runtime-agents/{agentId}/draft/publish")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeAgentVersionView publishDraft(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentPublishRequest request) {
        return runtimeAgentService.publishDraft(
                agentId, request.version(), request.expectedDigest(),
                identityService.currentPrincipal(), false);
    }

    @GetMapping("/runtime-agents/{agentId}/versions")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeAgentVersionView> listVersions(
            @PathVariable long agentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                runtimeAgentService.listVersions(
                        agentId, page, size, identityService.currentPrincipal(), false),
                view -> view);
    }

    @GetMapping("/runtime-agent-versions/{versionId}")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeAgentVersionView getVersion(@PathVariable long versionId) {
        return runtimeAgentService.getVersion(versionId);
    }

    @PostMapping("/runtime-agents/{agentId}/versions/{versionId}/activate")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeAgentVersionView activateVersion(
            @PathVariable long agentId,
            @PathVariable long versionId,
            @Valid @RequestBody(required = false) RuntimeAgentActivateRequest request) {
        Long expected = request == null ? null : request.expectedCurrentVersionId();
        return runtimeAgentService.activateVersion(
                agentId, versionId, expected, identityService.currentPrincipal(), false);
    }

    @GetMapping("/runtime-agent-options/models")
    @PreAuthorize("hasAuthority('runtime:read')")
    public List<RuntimeViews.RuntimeModelOptionView> modelOptions() {
        return runtimeAgentService.listModelOptions();
    }

    @GetMapping("/runtime-agent-options/skills")
    @PreAuthorize("hasAuthority('runtime:read')")
    public List<SkillLifecycleViews.SkillOptionView> skillOptions() {
        return runtimeAgentService.listSkillOptions();
    }

    @GetMapping("/runtime-agent-options/tools")
    @PreAuthorize("hasAuthority('runtime:read')")
    public List<RuntimeViews.RuntimeToolOptionView> toolOptions() {
        return runtimeAgentService.listToolOptions();
    }

    @GetMapping("/runtime-agents/builtin-skill-dependencies")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeBuiltinSkillStatusView builtinSkillDependencies() {
        return runtimeAgentService.getBuiltinSkillDependencies();
    }

    @PostMapping("/runtime-agents/builtin-skill-dependencies/prepare")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeBuiltinSkillStatusView prepareBuiltinSkillDependencies() {
        return runtimeAgentService.prepareBuiltinSkillDependencies(
                identityService.currentPrincipal());
    }

    @GetMapping("/runtime-module-bindings")
    @PreAuthorize("hasAuthority('runtime:read')")
    public List<RuntimeViews.RuntimeModuleBindingView> moduleBindings() {
        return runtimeAgentService.listModuleBindings();
    }

    @PostMapping("/runtime-module-bindings/{moduleCode}/activate")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeModuleBindingView activateModuleBinding(
            @PathVariable String moduleCode,
            @Valid @RequestBody RuntimeModuleBindingActivateRequest request) {
        return runtimeAgentService.activateModuleBinding(
                moduleCode, request.agentId(), request.versionId(), request.expectedRevision(),
                identityService.currentPrincipal());
    }

    @GetMapping("/runtime-models/{modelCode}/impact")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeImpactView modelImpact(@PathVariable String modelCode) {
        return runtimeGovernanceService.previewModelRetirement(modelCode);
    }

    @PostMapping("/runtime-models/{modelCode}/retire")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeRetireView retireModel(
            @PathVariable String modelCode, @Valid @RequestBody RuntimeRetireRequest request) {
        return runtimeGovernanceService.retireModel(
                modelCode, request.reason(), identityService.currentPrincipal());
    }

    @GetMapping("/runtime-agents/{agentId}/impact")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeImpactView agentImpact(@PathVariable long agentId) {
        return runtimeGovernanceService.previewAgentRetirement(agentId);
    }

    @PostMapping("/runtime-agents/{agentId}/retire")
    @PreAuthorize("hasAuthority('runtime:manage')")
    public RuntimeViews.RuntimeRetireView retireAgent(
            @PathVariable long agentId, @Valid @RequestBody RuntimeRetireRequest request) {
        return runtimeGovernanceService.retireAgent(
                agentId, request.reason(), identityService.currentPrincipal());
    }

    @GetMapping("/runtime/creator/agents")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeAgentView> listOwnedAgents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return PageResponse.from(
                runtimeAgentService.listAgents(
                        page, size, keyword, status, false, identityService.currentPrincipal().id()),
                view -> view);
    }

    @PostMapping("/runtime/creator/agents")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public ResponseEntity<RuntimeViews.RuntimeAgentView> createOwnedAgent(
            @Valid @RequestBody CreateRuntimeAgentRequest request) {
        RuntimeViews.RuntimeAgentView agent = runtimeAgentService.createAgent(
                request.agentCode(), request.name(), request.description(),
                request.iconUrl(), request.visibility(), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/runtime/creator/agents/{agentId}")
                .buildAndExpand(agent.id())
                .toUri();
        return ResponseEntity.created(location).body(agent);
    }

    @GetMapping("/runtime/creator/agents/{agentId}/versions")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeAgentVersionView> listOwnedVersions(
            @PathVariable long agentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                runtimeAgentService.listVersions(
                        agentId, page, size, identityService.currentPrincipal(), true),
                view -> view);
    }

    @GetMapping("/runtime/creator/agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeAgentDraftView getOwnedDraft(
            @PathVariable long agentId, @RequestParam(required = false) Long baseVersionId) {
        return runtimeAgentService.getDraft(
                agentId, baseVersionId, identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeAgentDraftView createOwnedDraft(
            @PathVariable long agentId, @RequestParam(required = false) Long baseVersionId) {
        return runtimeAgentService.createDraft(
                agentId, baseVersionId, identityService.currentPrincipal(), true);
    }

    @PutMapping("/runtime/creator/agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeAgentDraftView saveOwnedDraft(
            @PathVariable long agentId,
            @RequestParam(required = false) Long baseVersionId,
            @RequestParam(required = false) String expectedDigest,
            @Valid @RequestBody RuntimeAgentDraftPayloadRequest request) {
        return runtimeAgentService.saveDraft(
                agentId, request.toPayload(), baseVersionId, expectedDigest,
                identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/agents/{agentId}/draft/validate")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeValidationView validateOwnedDraft(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentDraftPayloadRequest request) {
        return runtimeAgentService.validateDraft(
                agentId, request.toPayload(), identityService.currentPrincipal(), true);
    }

    @DeleteMapping("/runtime/creator/agents/{agentId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public ResponseEntity<Void> discardOwnedDraft(@PathVariable long agentId) {
        runtimeAgentService.discardDraft(
                agentId, identityService.currentPrincipal(), true);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/runtime/creator/agents/{agentId}/draft/publish")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeAgentVersionView publishOwnedDraft(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentPublishRequest request) {
        return runtimeAgentService.publishDraft(
                agentId, request.version(), request.expectedDigest(),
                identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/agents/{agentId}/versions/{versionId}/activate")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeAgentVersionView activateOwnedVersion(
            @PathVariable long agentId,
            @PathVariable long versionId,
            @Valid @RequestBody(required = false) RuntimeAgentActivateRequest request) {
        Long expected = request == null ? null : request.expectedCurrentVersionId();
        return runtimeAgentService.activateVersion(
                agentId, versionId, expected, identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/agents/{agentId}/status")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeAgentView updateOwnedStatus(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentStatusRequest request) {
        return runtimeAgentService.updateStatus(
                agentId, request.status(), identityService.currentPrincipal(), true);
    }

    @PatchMapping("/runtime/creator/agents/{agentId}/identity")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeAgentView updateOwnedIdentity(
            @PathVariable long agentId, @Valid @RequestBody RuntimeAgentIdentityRequest request) {
        return runtimeAgentService.updateIdentity(
                agentId, request.name(), request.description(), request.iconUrl(),
                request.visibility(), identityService.currentPrincipal(), true);
    }

    public record CreateRuntimeAgentRequest(
            @NotBlank @Size(max = 64) String agentCode,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description,
            @Size(max = 1024) String iconUrl,
            @Pattern(regexp = "PRIVATE|PUBLIC") String visibility) {
    }

    public record RuntimeAgentIdentityRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description,
            @Size(max = 1024) String iconUrl,
            @Pattern(regexp = "PRIVATE|PUBLIC") String visibility) {
    }

    public record RuntimeAgentStatusRequest(
            @NotBlank @Pattern(regexp = "ACTIVE|DISABLED") String status) {
    }

    public record RuntimeAgentPublishRequest(
            @NotBlank @Size(max = 64) String version,
            @NotBlank @Size(max = 64) String expectedDigest) {
    }

    public record RuntimeAgentActivateRequest(@Positive Long expectedCurrentVersionId) {
    }

    public record RuntimeModuleBindingActivateRequest(
            @NotNull @Positive Long agentId,
            @NotNull @Positive Long versionId,
            @NotNull @Min(0) Long expectedRevision) {
    }

    public record RuntimeRetireRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record RuntimeAgentDraftPayloadRequest(
            @Size(max = 100000) String mainMarkdown,
            @Size(max = 100000) String systemPrompt,
            @Size(max = 32) String executorType,
            @Size(max = 64) String protocolVersion,
            @Size(max = 100) String modelCapabilityCode,
            @Size(max = 128) String defaultModelCode,
            @Size(max = 20) List<@NotBlank @Size(max = 128) String> selectableModelCodes,
            @Min(0) @Max(200) Integer temperatureBasisPoints,
            @Min(1) @Max(64) Integer maxTurns,
            @Min(1) @Max(64) Integer maxToolCalls,
            @Size(max = 32) String checkpointPolicy,
            @Size(max = 100000) String inputSchemaJson,
            @Size(max = 100000) String outputSchemaJson,
            @Size(max = 32) String responsePolicyMode,
            @Min(0) @Max(2) Integer maxRepairAttempts,
            @Valid @Size(max = 64) List<@NotNull SkillBindingRequest> skillBindings,
            @Valid @Size(max = 65) List<@NotNull ToolBindingRequest> toolBindings,
            @Valid @Size(max = 64) List<@NotNull ResourceRequest> resources) {

        RuntimeAgentPayload toPayload() {
            List<RuntimeAgentPayload.SkillBinding> skills = skillBindings == null
                    ? List.of()
                    : skillBindings.stream()
                            .map(binding -> new RuntimeAgentPayload.SkillBinding(
                                    binding.skillId(), binding.skillVersionId()))
                            .toList();
            List<RuntimeAgentPayload.ToolBinding> tools = toolBindings == null
                    ? List.of()
                    : toolBindings.stream()
                            .map(binding -> new RuntimeAgentPayload.ToolBinding(
                                    binding.toolCode(), binding.contractVersion(), binding.schemaDigest()))
                            .toList();
            List<RuntimeAgentPayload.Resource> resourceItems = resources == null
                    ? List.of()
                    : resources.stream()
                            .map(resource -> new RuntimeAgentPayload.Resource(
                                    resource.path(), resource.contentType(), resource.content()))
                            .toList();
            return new RuntimeAgentPayload(
                    mainMarkdown, systemPrompt, executorType, protocolVersion,
                    modelCapabilityCode, defaultModelCode, selectableModelCodes,
                    temperatureBasisPoints, maxTurns, maxToolCalls, checkpointPolicy,
                    inputSchemaJson, outputSchemaJson, responsePolicyMode, maxRepairAttempts,
                    skills, tools, resourceItems);
        }
    }

    public record SkillBindingRequest(
            @NotNull @Positive Long skillId,
            @NotNull @Positive Long skillVersionId) {
    }

    public record ToolBindingRequest(
            @NotBlank @Size(max = 100) String toolCode,
            @NotBlank @Size(max = 64) String contractVersion,
            @NotBlank @Size(max = 64) String schemaDigest) {
    }

    public record ResourceRequest(
            @NotBlank @Size(max = 512) String path,
            @NotBlank @Size(max = 128) String contentType,
            @NotNull @Size(max = 102400) String content) {
    }
}
