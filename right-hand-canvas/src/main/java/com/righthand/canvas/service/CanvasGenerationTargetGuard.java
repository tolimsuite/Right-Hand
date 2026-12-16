package com.righthand.canvas.service;

import com.righthand.canvas.infrastructure.persistence.CanvasObjectEntity;
import com.righthand.canvas.infrastructure.persistence.CanvasObjectRepository;
import com.righthand.generation.service.GenerationTarget;
import com.righthand.generation.service.ImageGenerationTargetGuard;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.project.service.WorkspaceAccessService;
import com.righthand.project.service.WorkspaceSnapshot;
import com.righthand.support.error.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CanvasGenerationTargetGuard implements ImageGenerationTargetGuard {
    private final WorkspaceAccessService workspaceAccessService;
    private final CanvasObjectRepository objectRepository;

    public CanvasGenerationTargetGuard(
            WorkspaceAccessService workspaceAccessService,
            CanvasObjectRepository objectRepository) {
        this.workspaceAccessService = workspaceAccessService;
        this.objectRepository = objectRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public GenerationTarget requireTarget(long workspaceId, String nodeId, LocalPrincipal actor) {
        WorkspaceSnapshot workspace = workspaceAccessService.requireReadable(workspaceId, actor);
        CanvasObjectEntity object = objectRepository.findByWorkspaceIdAndObjectId(workspaceId, nodeId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new NotFoundException(
                        "CANVAS_OBJECT_NOT_FOUND", "Canvas object was not found."));
        return new GenerationTarget(workspace.projectId(), workspaceId, object.getObjectId());
    }
}