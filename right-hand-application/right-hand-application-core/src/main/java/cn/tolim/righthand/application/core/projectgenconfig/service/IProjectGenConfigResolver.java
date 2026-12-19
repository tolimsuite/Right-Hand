package cn.tolim.righthand.application.core.projectgenconfig.service;

import cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene;

public interface IProjectGenConfigResolver {
    ResolvedSceneConfig resolve(
            Long projectId,
            Long userId,
            ProjectGenConfigScene scene,
            String requestedAgentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio);

    ResolvedSceneConfig resolve(
            Long projectId,
            Long episodeId,
            Long userId,
            ProjectGenConfigScene scene,
            String requestedAgentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio);
}
