package com.righthand.server.endpoint;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import com.righthand.skill.service.SkillDraftPayload;
import com.righthand.skill.service.SkillExecutionService;
import com.righthand.skill.service.SkillInputValue;
import com.righthand.skill.service.SkillLifecycleService;
import com.righthand.skill.service.SkillLifecycleViews;
import com.righthand.skill.service.SkillRunView;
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
@RequestMapping(ApiPaths.API_V1)
public class SkillLifecycleController {
    private final SkillLifecycleService skillLifecycleService;
    private final SkillExecutionService skillExecutionService;
    private final IdentityService identityService;

    public SkillLifecycleController(
            SkillLifecycleService skillLifecycleService,
            SkillExecutionService skillExecutionService,
            IdentityService identityService) {
        this.skillLifecycleService = skillLifecycleService;
        this.skillExecutionService = skillExecutionService;
        this.identityService = identityService;
    }

    @PostMapping("/skill-admin/skills")
    @PreAuthorize("hasAuthority('skill:manage')")
    public ResponseEntity<SkillLifecycleViews.SkillAdminView> createSkill(
            @Valid @RequestBody CreateSkillRequest request) {
        LocalPrincipal actor = identityService.currentPrincipal();
        SkillLifecycleViews.SkillAdminView skill = skillLifecycleService.createSkill(
                request.code(), request.name(), request.description(), request.capabilityDescription(),
                request.iconUrl(), request.visibility(), request.invocationScope(), actor);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_V1 + "/skill-admin/skills/{skillId}")
                .buildAndExpand(skill.id())
                .toUri();
        return ResponseEntity.created(location).body(skill);
    }

    @GetMapping("/skill-admin/skills")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillLifecycleViews.SkillAdminView> listSkills(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String visibility,
            @RequestParam(required = false) Boolean includeDeleted,
            @RequestParam(required = false) Long ownerUserId) {
        return PageResponse.from(
                skillLifecycleService.listSkills(
                        page, size, keyword, status, visibility, includeDeleted, ownerUserId),
                view -> view);
    }

    @GetMapping("/skill-admin/skills/{skillId}")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillLifecycleViews.SkillAdminView getSkill(@PathVariable long skillId) {
        return skillLifecycleService.getSkill(skillId);
    }

    @PatchMapping("/skill-admin/skills/{skillId}/identity")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillAdminView updateIdentity(
            @PathVariable long skillId, @Valid @RequestBody UpdateSkillIdentityRequest request) {
        return skillLifecycleService.updateIdentity(
                skillId, request.name(), request.description(), request.capabilityDescription(),
                request.iconUrl(), request.visibility(), request.invocationScope(),
                identityService.currentPrincipal(), false);
    }

    @PostMapping("/skill-admin/skills/{skillId}/status")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillAdminView updateStatus(
            @PathVariable long skillId, @Valid @RequestBody SkillStatusRequest request) {
        return skillLifecycleService.updateStatus(
                skillId, request.status(), identityService.currentPrincipal(), false);
    }

    @DeleteMapping("/skill-admin/skills/{skillId}")
    @PreAuthorize("hasAuthority('skill:manage')")
    public ResponseEntity<Void> deleteSkill(@PathVariable long skillId) {
        skillLifecycleService.removeSkill(skillId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/skill-admin/skills/{skillId}/restore")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillAdminView restoreSkill(@PathVariable long skillId) {
        return skillLifecycleService.restoreSkill(skillId);
    }

    @PutMapping("/skill-admin/skills/{skillId}/cover")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillAdminView updateCover(
            @PathVariable long skillId, @Valid @RequestBody SkillCoverRequest request) {
        return skillLifecycleService.updateCover(
                skillId, request.coverUrl(), request.altText(), request.width(), request.height(),
                identityService.currentPrincipal(), false);
    }

    @PostMapping("/skill-admin/skills/{skillId}/moderation/unpublish")
    @PreAuthorize("hasAuthority('skill:moderate')")
    public SkillLifecycleViews.SkillAdminView moderateUnpublish(
            @PathVariable long skillId, @Valid @RequestBody ModerateUnpublishRequest request) {
        return skillLifecycleService.moderateUnpublish(
                skillId, request.reason(), identityService.currentPrincipal());
    }

    @GetMapping("/skill-admin/publication-settings")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillLifecycleViews.SkillPublicationSettingsView publicationSettings() {
        return skillLifecycleService.getPublicationSettings();
    }

    @PutMapping("/skill-admin/publication-settings")
    @PreAuthorize("hasAuthority('skill:moderate')")
    public SkillLifecycleViews.SkillPublicationSettingsView updatePublicationSettings(
            @Valid @RequestBody PublicationSettingsRequest request) {
        return skillLifecycleService.updatePublicationSettings(
                request.allowUserPublicSkills(), identityService.currentPrincipal());
    }

    @GetMapping("/skill-admin/model-options")
    @PreAuthorize("hasAuthority('skill:read')")
    public List<SkillLifecycleViews.SkillModelOption> modelOptions() {
        return skillLifecycleService.listModelOptions();
    }

    @GetMapping("/skill-admin/dependency-options")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillLifecycleViews.SkillOptionView> dependencyOptions(
            @RequestParam long parentSkillId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillLifecycleService.dependencyOptions(parentSkillId, keyword, page, size),
                view -> view);
    }

    @GetMapping("/skill-admin/dependency-version-options")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillLifecycleViews.SkillDependencyLabel> dependencyVersionOptions(
            @RequestParam long childSkillId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillLifecycleService.dependencyVersionOptions(childSkillId, keyword, page, size),
                view -> view);
    }

    @PostMapping("/skill-admin/dependency-labels")
    @PreAuthorize("hasAuthority('skill:read')")
    public List<SkillLifecycleViews.SkillDependencyLabel> dependencyLabels(
            @Valid @RequestBody DependencyLabelsRequest request) {
        return skillLifecycleService.dependencyLabels(request.versionIds());
    }

    @GetMapping("/skill-admin/runs")
    @PreAuthorize("hasAuthority('skill:run:read')")
    public PageResponse<SkillRunView> listAdminRuns(
            @RequestParam(required = false) Long skillId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillExecutionService.searchRuns(skillId, userId, status, page, size),
                view -> view);
    }

    @GetMapping("/skill-admin/runs/{runId}")
    @PreAuthorize("hasAuthority('skill:run:read')")
    public SkillRunView getAdminRun(@PathVariable long runId) {
        return skillExecutionService.getRunForAdmin(runId);
    }

    @GetMapping("/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillDraftView getDraft(
            @PathVariable long skillId, @RequestParam(required = false) Long baseVersionId) {
        return skillLifecycleService.getDraft(
                skillId, baseVersionId, identityService.currentPrincipal(), false);
    }

    @PostMapping("/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillDraftView createDraft(
            @PathVariable long skillId, @RequestParam(required = false) Long baseVersionId) {
        return skillLifecycleService.createDraft(
                skillId, baseVersionId, identityService.currentPrincipal(), false);
    }

    @PutMapping("/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillDraftView saveDraft(
            @PathVariable long skillId,
            @RequestParam(required = false) Long baseVersionId,
            @RequestParam(required = false) String expectedDigest,
            @Valid @RequestBody DraftPayloadRequest request) {
        return skillLifecycleService.saveDraft(
                skillId, request.toPayload(), baseVersionId, expectedDigest,
                identityService.currentPrincipal(), false);
    }

    @PostMapping("/skills/{skillId}/draft/validate")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillValidationView validateDraft(
            @PathVariable long skillId, @Valid @RequestBody DraftPayloadRequest request) {
        return skillLifecycleService.validateDraft(
                skillId, request.toPayload(), identityService.currentPrincipal(), false);
    }

    @DeleteMapping("/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('skill:manage')")
    public ResponseEntity<Void> discardDraft(@PathVariable long skillId) {
        skillLifecycleService.discardDraft(
                skillId, identityService.currentPrincipal(), false);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/skills/{skillId}/draft/publish")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillVersionDetailView publishDraft(
            @PathVariable long skillId, @Valid @RequestBody PublishDraftRequest request) {
        return skillLifecycleService.publishDraft(
                skillId, request.version(), request.expectedDigest(),
                identityService.currentPrincipal(), false);
    }

    @PostMapping("/skills/{skillId}/draft/try-run")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillRunView tryRunDraft(
            @PathVariable long skillId, @Valid @RequestBody TryRunDraftRequest request) {
        return skillLifecycleService.tryRunDraft(
                skillId, request.modelCode(), request.input(), request.clientRequestId(),
                toInputValues(request.inputValues()), identityService.currentPrincipal(), false);
    }

    @GetMapping("/skills/{skillId}/versions")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillLifecycleViews.SkillVersionDetailView> listVersions(
            @PathVariable long skillId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillLifecycleService.listVersions(
                        skillId, page, size, identityService.currentPrincipal(), false),
                view -> view);
    }

    @GetMapping("/skill-versions/{versionId}")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillLifecycleViews.SkillVersionDetailView getVersion(@PathVariable long versionId) {
        return skillLifecycleService.getVersion(versionId);
    }

    @PostMapping("/skills/{skillId}/versions/{versionId}/activate")
    @PreAuthorize("hasAuthority('skill:manage')")
    public SkillLifecycleViews.SkillVersionDetailView activateVersion(
            @PathVariable long skillId,
            @PathVariable long versionId,
            @Valid @RequestBody(required = false) ActivateVersionRequest request) {
        Long expectedCurrentVersionId = request == null ? null : request.expectedCurrentVersionId();
        return skillLifecycleService.activateVersion(
                skillId, versionId, expectedCurrentVersionId,
                identityService.currentPrincipal(), false);
    }

    @GetMapping("/runtime/creator/skills")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<SkillLifecycleViews.SkillAdminView> listOwnedSkills(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return PageResponse.from(
                skillLifecycleService.listOwnedSkills(
                        identityService.currentPrincipal().id(), page, size, keyword, status),
                view -> view);
    }

    @GetMapping("/runtime/creator/skills/{skillId}/versions")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<SkillLifecycleViews.SkillVersionDetailView> listOwnedVersions(
            @PathVariable long skillId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillLifecycleService.listVersions(
                        skillId, page, size, identityService.currentPrincipal(), true),
                view -> view);
    }

    @GetMapping("/runtime/creator/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillDraftView getOwnedDraft(
            @PathVariable long skillId, @RequestParam(required = false) Long baseVersionId) {
        return skillLifecycleService.getDraft(
                skillId, baseVersionId, identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillDraftView createOwnedDraft(
            @PathVariable long skillId, @RequestParam(required = false) Long baseVersionId) {
        return skillLifecycleService.createDraft(
                skillId, baseVersionId, identityService.currentPrincipal(), true);
    }

    @PutMapping("/runtime/creator/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillDraftView saveOwnedDraft(
            @PathVariable long skillId,
            @RequestParam(required = false) Long baseVersionId,
            @RequestParam(required = false) String expectedDigest,
            @Valid @RequestBody DraftPayloadRequest request) {
        return skillLifecycleService.saveDraft(
                skillId, request.toPayload(), baseVersionId, expectedDigest,
                identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/skills/{skillId}/draft/validate")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillValidationView validateOwnedDraft(
            @PathVariable long skillId, @Valid @RequestBody DraftPayloadRequest request) {
        return skillLifecycleService.validateDraft(
                skillId, request.toPayload(), identityService.currentPrincipal(), true);
    }

    @DeleteMapping("/runtime/creator/skills/{skillId}/draft")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public ResponseEntity<Void> discardOwnedDraft(@PathVariable long skillId) {
        skillLifecycleService.discardDraft(
                skillId, identityService.currentPrincipal(), true);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/runtime/creator/skills/{skillId}/draft/publish")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillVersionDetailView publishOwnedDraft(
            @PathVariable long skillId, @Valid @RequestBody PublishDraftRequest request) {
        return skillLifecycleService.publishDraft(
                skillId, request.version(), request.expectedDigest(),
                identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/skills/{skillId}/draft/try-run")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillRunView tryRunOwnedDraft(
            @PathVariable long skillId, @Valid @RequestBody TryRunDraftRequest request) {
        return skillLifecycleService.tryRunDraft(
                skillId, request.modelCode(), request.input(), request.clientRequestId(),
                toInputValues(request.inputValues()), identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/skills/{skillId}/versions/{versionId}/activate")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillVersionDetailView activateOwnedVersion(
            @PathVariable long skillId,
            @PathVariable long versionId,
            @Valid @RequestBody(required = false) ActivateVersionRequest request) {
        Long expectedCurrentVersionId = request == null ? null : request.expectedCurrentVersionId();
        return skillLifecycleService.activateVersion(
                skillId, versionId, expectedCurrentVersionId,
                identityService.currentPrincipal(), true);
    }

    @PatchMapping("/runtime/creator/skills/{skillId}/identity")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillAdminView updateOwnedIdentity(
            @PathVariable long skillId, @Valid @RequestBody UpdateSkillIdentityRequest request) {
        return skillLifecycleService.updateIdentity(
                skillId, request.name(), request.description(), request.capabilityDescription(),
                request.iconUrl(), request.visibility(), request.invocationScope(),
                identityService.currentPrincipal(), true);
    }

    @PostMapping("/runtime/creator/skills/{skillId}/status")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillAdminView updateOwnedStatus(
            @PathVariable long skillId, @Valid @RequestBody SkillStatusRequest request) {
        return skillLifecycleService.updateStatus(
                skillId, request.status(), identityService.currentPrincipal(), true);
    }

    @PutMapping("/runtime/creator/skills/{skillId}/cover")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public SkillLifecycleViews.SkillAdminView updateOwnedCover(
            @PathVariable long skillId, @Valid @RequestBody SkillCoverRequest request) {
        return skillLifecycleService.updateCover(
                skillId, request.coverUrl(), request.altText(), request.width(), request.height(),
                identityService.currentPrincipal(), true);
    }

    private static List<SkillInputValue> toInputValues(List<SkillInputValueRequest> inputValues) {
        if (inputValues == null) {
            return List.of();
        }
        return inputValues.stream()
                .map(value -> new SkillInputValue(value.name(), value.value()))
                .toList();
    }

    public record CreateSkillRequest(
            @NotBlank @Size(max = 128) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description,
            @Size(max = 4000) String capabilityDescription,
            @Size(max = 1024) String iconUrl,
            @Pattern(regexp = "PRIVATE|PUBLIC") String visibility,
            @Pattern(regexp = "ENTRYPOINT|INTERNAL") String invocationScope) {
    }

    public record UpdateSkillIdentityRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description,
            @Size(max = 4000) String capabilityDescription,
            @Size(max = 1024) String iconUrl,
            @Pattern(regexp = "PRIVATE|PUBLIC") String visibility,
            @Pattern(regexp = "ENTRYPOINT|INTERNAL") String invocationScope) {
    }

    public record SkillStatusRequest(
            @NotBlank @Pattern(regexp = "PUBLISHED|DISABLED") String status) {
    }

    public record SkillCoverRequest(
            @NotBlank @Size(max = 1024) String coverUrl,
            @Size(max = 500) String altText,
            @Positive Integer width,
            @Positive Integer height) {
    }

    public record ModerateUnpublishRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record PublicationSettingsRequest(@NotNull Boolean allowUserPublicSkills) {
    }

    public record DependencyLabelsRequest(
            @NotNull @Size(min = 1, max = 64) List<@NotNull Long> versionIds) {
    }

    public record PublishDraftRequest(
            @NotBlank @Size(max = 64) String version,
            @NotBlank @Size(max = 64) String expectedDigest) {
    }

    public record ActivateVersionRequest(@Positive Long expectedCurrentVersionId) {
    }

    public record SkillInputValueRequest(
            @NotBlank @Size(max = 128) String name,
            @NotNull @Size(max = 2000) String value) {
    }

    public record TryRunDraftRequest(
            @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 100000) String input,
            @NotBlank @Size(max = 128) String clientRequestId,
            @Valid List<@NotNull SkillInputValueRequest> inputValues) {
    }

    public record DraftPayloadRequest(
            @Size(max = 100000) String systemPrompt,
            @Size(max = 100000) String skillMarkdown,
            @Size(max = 100000) String inputSchemaJson,
            @Size(max = 100000) String outputSchemaJson,
            @Size(max = 128) String defaultModelCode,
            @Size(max = 20) List<@NotBlank @Size(max = 128) String> selectableModelCodes,
            @Min(1) @Max(1600000) Integer maxOutputTokens,
            @Min(1024) @Max(1600000) Integer contextWindowTokens,
            @Min(0) @Max(1600000) Integer safetyMarginTokens,
            @Size(max = 100000) String definitionJson,
            @Valid @Size(max = 64) List<@NotNull DraftResourceRequest> resources,
            @Valid @Size(max = 16) List<@NotNull DraftDependencyRequest> dependencies) {

        SkillDraftPayload toPayload() {
            List<SkillDraftPayload.SkillDraftResource> resourceItems = resources == null
                    ? List.of()
                    : resources.stream()
                            .map(resource -> new SkillDraftPayload.SkillDraftResource(
                                    resource.path(), resource.contentType(), resource.content()))
                            .toList();
            List<SkillDraftPayload.SkillDraftDependency> dependencyItems = dependencies == null
                    ? List.of()
                    : dependencies.stream()
                            .map(dependency -> new SkillDraftPayload.SkillDraftDependency(
                                    dependency.relationKey(), dependency.childSkillId(),
                                    dependency.childVersionId(), dependency.required()))
                            .toList();
            return new SkillDraftPayload(
                    systemPrompt, skillMarkdown, inputSchemaJson, outputSchemaJson,
                    defaultModelCode, selectableModelCodes, maxOutputTokens,
                    contextWindowTokens, safetyMarginTokens, definitionJson,
                    resourceItems, dependencyItems);
        }
    }

    public record DraftResourceRequest(
            @NotBlank @Size(max = 512) String path,
            @NotBlank @Size(max = 128) String contentType,
            @NotNull @Size(max = 102400) String content) {
    }

    public record DraftDependencyRequest(
            @NotBlank @Size(max = 64) String relationKey,
            @NotNull @Positive Long childSkillId,
            @NotNull @Positive Long childVersionId,
            Boolean required) {
    }
}
