package cn.tolim.righthand.application.core.director.canvas;

import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasResourceService;
import cn.tolim.righthand.application.core.director.DirectorException;
import cn.tolim.righthand.application.core.director.DirectorScopeAccess;
import cn.tolim.righthand.application.core.director.ProjectDirectorScopeAccess;
import cn.tolim.righthand.application.core.director.canvas.mapper.DirectorCanvasLockMapper;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.project.service.IProjectContentGuardService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Primary
@Service
@RequiredArgsConstructor
public class CanvasDirectorScopeAccess implements DirectorScopeAccess {
    private final CanvasAccessService access;
    private final CanvasResourceService resources;
    private final CanvasMapper canvas;
    private final DirectorCanvasLockMapper locks;
    private final IProjectContentGuardService contentGuard;
    private final ProjectDirectorScopeAccess ordinaryProjects;
    private final IRightHandComicProjectService projects;

    @Override
    public RightHandComicProject require(Long projectId, Long workspaceId, Long userId, boolean write) {
        if (workspaceId == null) {
            RightHandComicProject kind = projects.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                    .select(RightHandComicProject::getId, RightHandComicProject::getProjectType)
                    .eq(RightHandComicProject::getId, projectId));
            if (kind != null && !"canvas".equals(kind.getProjectType()))
                return ordinaryProjects.require(projectId, null, userId, write);
        }
        if (write && TransactionSynchronizationManager.isActualTransactionActive()) {
            locks.member(projectId, userId);
            if (workspaceId != null && canvas.selectWorkspaceForUpdate(workspaceId) == null)
                throw DirectorException.denied();
        }
        access.requireRole(
                projectId,
                userId,
                write ? new String[] {"OWNER", "EDITOR"} : new String[] {"OWNER", "EDITOR", "VIEWER"});
        if (workspaceId != null) {
            var workspace = access.requireWorkspace(workspaceId, userId);
            if (!projectId.equals(workspace.getProjectId())) throw DirectorException.denied();
        }
        RightHandComicProject project = access.requireProject(projectId, userId);
        if (write) contentGuard.assertProjectEditable(project);
        return project;
    }

    @Override
    public void requireResources(Long projectId, Long workspaceId, Long userId, List<Long> ids) {
        if (ids.isEmpty()) return;
        if (workspaceId == null) throw DirectorException.invalid();
        require(projectId, workspaceId, userId, false);
        resources.requireResources(workspaceId, ids, userId);
    }
}
