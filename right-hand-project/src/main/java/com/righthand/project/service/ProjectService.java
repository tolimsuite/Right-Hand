package com.righthand.project.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.project.infrastructure.persistence.ProjectEntity;
import com.righthand.project.infrastructure.persistence.ProjectRepository;
import com.righthand.project.infrastructure.persistence.WorkspaceEntity;
import com.righthand.project.infrastructure.persistence.WorkspaceRepository;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ProjectService {
    private static final int MAX_PAGE_SIZE = 100;

    private final ProjectRepository projectRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceAccessService workspaceAccessService;
    private final Clock clock;

    public ProjectService(
            ProjectRepository projectRepository,
            WorkspaceRepository workspaceRepository,
            WorkspaceAccessService workspaceAccessService,
            Clock clock) {
        this.projectRepository = projectRepository;
        this.workspaceRepository = workspaceRepository;
        this.workspaceAccessService = workspaceAccessService;
        this.clock = clock;
    }

    @Transactional
    public ProjectView createProject(String name, String description, LocalPrincipal actor) {
        if (!StringUtils.hasText(name) || name.trim().length() > 160) {
            throw new ValidationException("INVALID_PROJECT_NAME", "Project name must be between 1 and 160 characters.");
        }
        if (description != null && description.length() > 4000) {
            throw new ValidationException("INVALID_PROJECT_DESCRIPTION", "Project description is too long.");
        }
        Instant now = clock.instant();
        ProjectEntity project = projectRepository.save(
                new ProjectEntity(name.trim(), description, actor.id(), now));
        WorkspaceEntity workspace = workspaceRepository.save(
                new WorkspaceEntity(project.getId(), "Main", now));
        return toView(project, workspace.getId());
    }

    @Transactional(readOnly = true)
    public PageResult<ProjectView> listProjects(LocalPrincipal actor, int page, int size) {
        validatePage(page, size);
        Page<ProjectEntity> result = projectRepository.findByOwnerUserIdOrderByIdDesc(
                actor.id(), PageRequest.of(page, size));
        List<ProjectView> items = new ArrayList<>();
        for (ProjectEntity project : result.getContent()) {
            WorkspaceEntity workspace = workspaceRepository.findByProjectId(project.getId())
                    .orElseThrow(() -> new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found."));
            items.add(toView(project, workspace.getId()));
        }
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ProjectView getProject(long projectId, LocalPrincipal actor) {
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new NotFoundException("PROJECT_NOT_FOUND", "Project was not found."));
        if (!actor.isAdmin() && project.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException("PROJECT_ACCESS_DENIED", "You do not have access to this project.");
        }
        WorkspaceEntity workspace = workspaceRepository.findByProjectId(project.getId())
                .orElseThrow(() -> new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found."));
        return toView(project, workspace.getId());
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static ProjectView toView(ProjectEntity project, long workspaceId) {
        return new ProjectView(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getOwnerUserId(),
                workspaceId,
                project.getCreatedAt(),
                project.getUpdatedAt());
    }
}
