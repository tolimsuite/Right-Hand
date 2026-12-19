package cn.tolim.righthand.application.core.platform.service;

public interface IStoryboardSceneSnapshotService {
    int synchronizeSceneName(Long projectId, Long userId, String oldName, String newName);
}
