package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineGetRequest;
import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineResult;
import cn.tolim.righthand.application.core.compose.dto.timeline.EpisodeTimelineSaveRequest;

public interface EpisodeTimelineService {

    EpisodeTimelineResult getTimeline(EpisodeTimelineGetRequest request);

    EpisodeTimelineResult saveTimeline(EpisodeTimelineSaveRequest request);
}
