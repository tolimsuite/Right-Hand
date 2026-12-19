package cn.tolim.righthand.application.core.media.cleanup;

import java.util.Collection;

public interface IGenerationArtifactCleanupService {
    void cleanupByStoryboardIds(Collection<Long> storyboardIds);

    void cleanupByEpisode(Long projectId, Long episodeId);

    void cleanupByProject(Long projectId);
}
