package cn.tolim.righthand.application.core.canvas.runtime;

import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolInvocation;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class CanvasStoryScopeAccess {
    private final CanvasAccessService accessService;

    public CanvasStoryScopeAccess(CanvasAccessService accessService) {
        this.accessService = Objects.requireNonNull(accessService);
    }

    public static Long planningProjectId(Long projectId, Long workspaceId, String manifestJson) {
        if (workspaceId == null || workspaceId < 1) throw denied();
        RuntimeToolInvocation manifest = new RuntimeToolInvocation();
        manifest.setContextManifestJson(manifestJson);
        var workspace = CanvasAssistantContextManifest.requireWorkspace(manifest, String.valueOf(workspaceId), true);
        if (projectId != null && projectId != 0L && !Objects.equals(projectId, workspace.projectId())) throw denied();
        CanvasAssistantContextManifest.requireScope(manifestJson, workspace.projectId(), workspaceId, true);
        return workspace.projectId();
    }

    public Long authorizeProject(Long userId, Long projectId, Long workspaceId, String manifestJson) {
        if (userId == null || userId < 1) throw denied();
        Long expectedProject = planningProjectId(projectId, workspaceId, manifestJson);
        var workspace = accessService.requireWorkspace(workspaceId, userId, "OWNER", "EDITOR");
        if (!Objects.equals(workspace.getProjectId(), expectedProject)) throw denied();
        return expectedProject;
    }

    private static ServiceException denied() {
        return new ServiceException("STORY_CANVAS_SCOPE_INVALID");
    }
}
