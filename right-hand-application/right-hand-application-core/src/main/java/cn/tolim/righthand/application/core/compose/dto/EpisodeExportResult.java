package cn.tolim.righthand.application.core.compose.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Data;

@Data
public class EpisodeExportResult {

    private Long episodeEditorId;

    private String exportTaskId;

    private Integer exportStatus;

    private Boolean reused;

    @MediaUrl
    private String finalVideoUrl;
}
