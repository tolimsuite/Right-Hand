package cn.tolim.righthand.application.core.director;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
public class DirectorPermissionGuard {
    private final IRightHandComicProjectService projects;
    private final DirectorScopeAccess scopes;

    public void require(Long projectId, Long workspaceId, Long userId, boolean write) {
        if (write && TransactionSynchronizationManager.isActualTransactionActive()) {
            RightHandComicProject project = projects
                    .list(Wrappers.<RightHandComicProject>lambdaQuery()
                            .select(
                                    RightHandComicProject::getId,
                                    RightHandComicProject::getUserId,
                                    RightHandComicProject::getDelFlag,
                                    RightHandComicProject::getIsPublic)
                            .eq(RightHandComicProject::getId, projectId)
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (project == null || !"0".equals(project.getDelFlag())) throw DirectorException.denied();
        }
        scopes.require(projectId, workspaceId, userId, write);
    }
}
