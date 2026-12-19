package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosResult;

public interface EpisodeSegmentExportService {

    EpisodeSegmentVideosResult listSegmentVideos(EpisodeSegmentVideosRequest request);
}
