package com.righthand.project.service;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.project.infrastructure.persistence.ProjectEntity;
import com.righthand.project.infrastructure.persistence.ProjectRepository;
import com.righthand.project.infrastructure.persistence.WorkspaceEntity;
import com.righthand.project.infrastructure.persistence.WorkspaceRepository;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceAccessService {
    private final WorkspaceRepository workspaceRepository;
    private final ProjectRepository projectRepository;
    private final Clock clock;

    public WorkspaceAccessService(
            WorkspaceRepository workspaceRepository,
            ProjectRepository projectRepository,
            Clock clock) {
        this.workspaceRepository = workspaceRepository;
        this.projectRepository = projectRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public WorkspaceSnapshot requireReadable(long workspaceId, LocalPrincipal actor) {
        WorkspaceEntity workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found."));
        assertCanAccess(workspace, actor);
        return snapshot(workspace);
    }

    @Transactional
    public WorkspaceSnapshot lockForMutation(long workspaceId, LocalPrincipal actor) {
        WorkspaceEntity workspace = workspaceRepository.findByIdForUpdate(workspaceId)
                .orElseThrow(() -> new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found."));
        assertCanAccess(workspace, actor);
        return snapshot(workspace);
    }

    @Transactional
    public WorkspaceSnapshot advance(long workspaceId) {
        WorkspaceEntity workspace = workspaceRepository.findByIdForUpdate(workspaceId)
                .orElseThrow(() -> new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found."));
        workspace.advance(clock.instant());
        return snapshot(workspace);
    }

    // Callers are trusted domain events that verified workspace access when the originating task was submitted.
    @Transactional
    public WorkspaceSnapshot lockForSystemMutation(long workspaceId) {
        WorkspaceEntity workspace = workspaceRepository.findByIdForUpdate(workspaceId)
                .orElseThrow(() -> new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found."));
        return snapshot(workspace);
    }

    private void assertCanAccess(WorkspaceEntity workspace, LocalPrincipal actor) {
        if (actor.isAdmin()) {
            return;
        }
        ProjectEntity project = projectRepository.findById(workspace.getProjectId())
                .orElseThrow(() -> new NotFoundException("PROJECT_NOT_FOUND", "Project was not found."));
        if (project.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException("WORKSPACE_ACCESS_DENIED", "You do not have access to this workspace.");
        }
    }

    private static WorkspaceSnapshot snapshot(WorkspaceEntity workspace) {
        return new WorkspaceSnapshot(
                workspace.getId(),
                workspace.getProjectId(),
                workspace.getTitle(),
                workspace.getRevision(),
                workspace.getEventSeq());
    }
}
