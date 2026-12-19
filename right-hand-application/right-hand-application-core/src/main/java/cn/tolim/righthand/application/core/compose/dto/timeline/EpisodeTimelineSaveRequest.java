package cn.tolim.righthand.application.core.compose.dto.timeline;

import lombok.Data;

@Data
public class EpisodeTimelineSaveRequest {

    private Long episodeEditorId;

    private Long projectId;

    private Long episodeId;

    private TimelineData timeline;
}
