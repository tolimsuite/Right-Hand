package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.dto.ComposeAcceptResult;
import cn.tolim.righthand.application.core.compose.dto.ComposeStatusRequest;
import cn.tolim.righthand.application.core.compose.dto.ComposeStatusResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportStatusRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportStatusResult;
import cn.tolim.righthand.application.core.compose.dto.StoryboardComposeRequest;

public interface VideoComposeService {

    ComposeAcceptResult composeWithVoiceover(StoryboardComposeRequest request);

    EpisodeExportResult exportEpisode(EpisodeExportRequest request);

    EpisodeExportStatusResult queryExportStatus(EpisodeExportStatusRequest request);

    ComposeStatusResult queryComposeStatus(ComposeStatusRequest request);

    void cancelVoiceover(ComposeStatusRequest request);

    void cancelExport(EpisodeExportStatusRequest request);
}
