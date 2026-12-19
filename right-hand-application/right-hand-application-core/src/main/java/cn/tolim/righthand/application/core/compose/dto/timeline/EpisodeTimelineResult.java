package cn.tolim.righthand.application.core.compose.dto.timeline;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class EpisodeTimelineResult {

    private Long episodeEditorId;

    private Long projectId;

    private Long episodeId;

    private Integer exportStatus;

    private Integer exportProgress;

    @MediaUrl
    private String finalVideoUrl;

    private String errorMsg;

    private TimelineData timeline;
}
