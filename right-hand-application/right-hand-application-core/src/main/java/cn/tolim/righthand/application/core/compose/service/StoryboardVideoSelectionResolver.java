package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import java.util.Collection;
import java.util.Map;

public interface StoryboardVideoSelectionResolver {

    Map<Long, RightHandGenRecord> resolve(Long projectId, Long episodeId, Long userId, Collection<Long> storyboardIds);
}
