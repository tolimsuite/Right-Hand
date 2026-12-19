package cn.tolim.righthand.application.core.director;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import java.util.List;

public interface DirectorScopeAccess {
    RightHandComicProject require(Long projectId, Long workspaceId, Long userId, boolean write);

    void requireResources(Long projectId, Long workspaceId, Long userId, List<Long> resourceIds);
}
