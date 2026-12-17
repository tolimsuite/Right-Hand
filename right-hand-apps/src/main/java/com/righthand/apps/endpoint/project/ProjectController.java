package com.righthand.apps.endpoint.project;

import com.righthand.identity.service.IdentityService;
import com.righthand.project.service.ProjectService;
import com.righthand.project.service.ProjectView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/projects")
public class ProjectController {
    private final ProjectService projectService;
    private final IdentityService identityService;

    public ProjectController(ProjectService projectService, IdentityService identityService) {
        this.projectService = projectService;
        this.identityService = identityService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('project:write')")
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody CreateProjectRequest request) {
        ProjectView project = projectService.createProject(
                request.name(), request.description(), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{projectId}")
                .buildAndExpand(project.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(project));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('project:read')")
    public PageResponse<ProjectResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                projectService.listProjects(identityService.currentPrincipal(), page, size),
                ProjectController::toResponse);
    }

    @GetMapping("/{projectId}")
    @PreAuthorize("hasAuthority('project:read')")
    public ProjectResponse get(@PathVariable long projectId) {
        return toResponse(projectService.getProject(projectId, identityService.currentPrincipal()));
    }

    private static ProjectResponse toResponse(ProjectView project) {
        return new ProjectResponse(
                project.id(),
                project.name(),
                project.description(),
                project.ownerUserId(),
                project.workspaceId(),
                project.createdAt(),
                project.updatedAt());
    }

    public record CreateProjectRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 4000) String description) {
    }

    public record ProjectResponse(
            long id,
            String name,
            String description,
            long ownerUserId,
            long workspaceId,
            Instant createdAt,
            Instant updatedAt) {
    }
}
