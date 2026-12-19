package cn.tolim.righthand.application.core.compose.util;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.compose.dto.ComposeGroupDto;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSegment;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class TimelineSubtitleMatcher {

    private TimelineSubtitleMatcher() {}

    public static List<TimelineSegment> match(List<ComposeGroupDto> groups, List<TimelineSegment> segments) {
        List<TimelineSegment> result = new ArrayList<>();
        if (CollectionUtil.isEmpty(groups)) {
            return result;
        }
        for (int i = 0; i < groups.size(); i++) {
            result.add(null);
        }
        if (CollectionUtil.isEmpty(segments)) {
            return result;
        }

        Map<Long, TimelineSegment> segmentByStoryboardId = buildStoryboardIndex(segments);

        for (int i = 0; i < groups.size(); i++) {
            ComposeGroupDto group = groups.get(i);
            if (Objects.isNull(group)) {
                continue;
            }
            result.set(i, segmentByStoryboardId.get(group.getStoryboardId()));
        }
        return result;
    }

    private static Map<Long, TimelineSegment> buildStoryboardIndex(List<TimelineSegment> segments) {
        Map<Long, TimelineSegment> result = new HashMap<>();
        Set<Long> ambiguousIds = new HashSet<>();
        for (TimelineSegment segment : segments) {
            if (Objects.isNull(segment) || Objects.isNull(segment.getStoryboardId())) {
                continue;
            }
            Long storyboardId = segment.getStoryboardId();
            if (result.containsKey(storyboardId)) {
                result.remove(storyboardId);
                ambiguousIds.add(storyboardId);
            } else if (!ambiguousIds.contains(storyboardId)) {
                result.put(storyboardId, segment);
            }
        }
        return result;
    }
}
