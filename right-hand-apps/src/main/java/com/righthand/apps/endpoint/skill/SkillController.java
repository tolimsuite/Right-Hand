package com.righthand.apps.endpoint.skill;

import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.skill.service.skill.SkillDetailView;
import com.righthand.skill.service.resource.SkillResourceDetailView;
import com.righthand.skill.service.resource.SkillResourceService;
import com.righthand.skill.service.resource.SkillResourceView;
import com.righthand.skill.service.skill.SkillService;
import com.righthand.skill.service.version.SkillVersionView;
import com.righthand.skill.service.skill.SkillView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class SkillController {
    private static final int MAX_MANIFEST_LENGTH = 65536;
    private static final int MAX_RESOURCE_PATH_LENGTH = 512;
    private static final int MAX_RESOURCE_CONTENT_LENGTH = 262144;
    private static final String SHA_256_HEX_PATTERN = "^[0-9a-fA-F]{64}$";

    private final SkillService skillService;
    private final SkillResourceService skillResourceService;
    private final IdentityService identityService;

    public SkillController(
            SkillService skillService,
            SkillResourceService skillResourceService,
            IdentityService identityService) {
        this.skillService = skillService;
        this.skillResourceService = skillResourceService;
        this.identityService = identityService;
    }

    @PostMapping("/skills")
    @PreAuthorize("hasAuthority('skill:manage')")
    public ResponseEntity<SkillDetailResponse> create(
            @Valid @RequestBody CreateSkillRequest request) {
        SkillDetailView skill = skillService.createSkill(
                request.code(), request.name(), request.description(), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{skillId}")
                .buildAndExpand(skill.id())
                .toUri();
        return ResponseEntity.created(location).body(toDetailResponse(skill));
    }

    @GetMapping("/skills")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillSummaryResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(skillService.listSkills(page, size), SkillController::toSummaryResponse);
    }

    @GetMapping("/skills/{skillId}")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillDetailResponse get(@PathVariable long skillId) {
        return toDetailResponse(skillService.getSkill(skillId));
    }

    @PostMapping("/skills/{skillId}/versions")
    @PreAuthorize("hasAuthority('skill:manage')")
    public ResponseEntity<SkillDetailResponse> publishVersion(
            @PathVariable long skillId,
            @Valid @RequestBody PublishSkillVersionRequest request) {
        SkillDetailView skill = skillService.publishVersion(
                skillId, request.version(), request.manifestJson(), request.packageDigest());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/skills/{skillId}")
                .buildAndExpand(skill.id())
                .toUri();
        return ResponseEntity.created(location).body(toDetailResponse(skill));
    }

    @PostMapping("/skill-versions/{versionId}/resources")
    @PreAuthorize("hasAuthority('skill:manage')")
    public ResponseEntity<SkillResourceResponse> createResource(
            @PathVariable long versionId, @Valid @RequestBody CreateSkillResourceRequest request) {
        SkillResourceView resource = skillResourceService.createResource(
                versionId, request.path(), request.contentType(), request.content());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/skill-versions/{versionId}/resources/{resourceId}")
                .buildAndExpand(versionId, resource.id())
                .toUri();
        return ResponseEntity.created(location).body(toResourceResponse(resource));
    }

    @GetMapping("/skill-versions/{versionId}/resources")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillResourceResponse> listResources(
            @PathVariable long versionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillResourceService.listResources(versionId, page, size), SkillController::toResourceResponse);
    }

    @GetMapping("/skill-versions/{versionId}/resources/{resourceId}")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillResourceDetailResponse getResource(
            @PathVariable long versionId, @PathVariable long resourceId) {
        return toResourceDetailResponse(skillResourceService.getResource(versionId, resourceId));
    }

    @DeleteMapping("/skill-versions/{versionId}/resources/{resourceId}")
    @PreAuthorize("hasAuthority('skill:manage')")
    public ResponseEntity<Void> deleteResource(
            @PathVariable long versionId, @PathVariable long resourceId) {
        skillResourceService.deleteResource(versionId, resourceId);
        return ResponseEntity.noContent().build();
    }

    private static SkillSummaryResponse toSummaryResponse(SkillView skill) {
        return new SkillSummaryResponse(
                skill.id(),
                skill.code(),
                skill.name(),
                skill.description(),
                skill.status(),
                skill.ownerUserId(),
                skill.createdAt(),
                skill.updatedAt());
    }

    private static SkillDetailResponse toDetailResponse(SkillDetailView skill) {
        return new SkillDetailResponse(
                skill.id(),
                skill.code(),
                skill.name(),
                skill.description(),
                skill.status(),
                skill.ownerUserId(),
                skill.createdAt(),
                skill.updatedAt(),
                skill.versions().stream().map(SkillController::toVersionResponse).toList());
    }

    private static SkillVersionResponse toVersionResponse(SkillVersionView version) {
        return new SkillVersionResponse(
                version.id(),
                version.version(),
                version.manifestJson(),
                version.packageDigest(),
                version.createdAt());
    }

    private static SkillResourceResponse toResourceResponse(SkillResourceView resource) {
        return new SkillResourceResponse(
                resource.id(),
                resource.path(),
                resource.contentType(),
                resource.size(),
                resource.sha256(),
                resource.createdAt());
    }

    private static SkillResourceDetailResponse toResourceDetailResponse(SkillResourceDetailView resource) {
        return new SkillResourceDetailResponse(
                resource.id(),
                resource.path(),
                resource.contentType(),
                resource.size(),
                resource.sha256(),
                resource.content(),
                resource.createdAt());
    }

    public record CreateSkillRequest(
            @NotBlank @Size(max = 128) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description) {
    }

    public record PublishSkillVersionRequest(
            @NotBlank @Size(max = 64) String version,
            @NotBlank @Size(max = MAX_MANIFEST_LENGTH) String manifestJson,
            @NotBlank @Pattern(regexp = SHA_256_HEX_PATTERN) String packageDigest) {
    }

    public record CreateSkillResourceRequest(
            @NotBlank @Size(max = MAX_RESOURCE_PATH_LENGTH) String path,
            @NotBlank @Size(max = 128) String contentType,
            @NotNull @Size(max = MAX_RESOURCE_CONTENT_LENGTH) String content) {
    }

    public record SkillSummaryResponse(
            long id,
            String code,
            String name,
            String description,
            String status,
            Long ownerUserId,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SkillDetailResponse(
            long id,
            String code,
            String name,
            String description,
            String status,
            Long ownerUserId,
            Instant createdAt,
            Instant updatedAt,
            List<SkillVersionResponse> versions) {
    }

    public record SkillVersionResponse(
            long id,
            String version,
            String manifestJson,
            String packageDigest,
            Instant createdAt) {
    }

    public record SkillResourceResponse(
            long id,
            String path,
            String contentType,
            int size,
            String sha256,
            Instant createdAt) {
    }

    public record SkillResourceDetailResponse(
            long id,
            String path,
            String contentType,
            int size,
            String sha256,
            String content,
            Instant createdAt) {
    }
}
