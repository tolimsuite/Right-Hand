package cn.tolim.righthand.application.core.director;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.project.service.IProjectContentGuardService;
import cn.tolim.righthand.application.core.project.service.IUserProjectBusinessService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProjectDirectorScopeAccess implements DirectorScopeAccess {
    private final IUserProjectBusinessService projects;
    private final IProjectContentGuardService guard;

    @Override
    public RightHandComicProject require(Long projectId, Long workspaceId, Long userId, boolean write) {
        if (workspaceId != null) throw new DirectorException("WORKSPACE_UNAVAILABLE", 409, "工作区尚未就绪");
        RightHandComicProject project = projects.selectUserProjectById(projectId, userId);
        if (project == null) throw DirectorException.denied();
        if (write) guard.assertProjectEditable(project);
        return project;
    }

    @Override
    public void requireResources(Long projectId, Long workspaceId, Long userId, List<Long> resourceIds) {
        if (!resourceIds.isEmpty()) throw new DirectorException("RESOURCE_UNAVAILABLE", 409, "素材尚未登记");
    }
}
