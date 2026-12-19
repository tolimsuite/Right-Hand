package cn.tolim.righthand.application.core.compose.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Data;

@Data
public class EpisodeExportStatusResult {

    private Long episodeEditorId;

    private Long projectId;

    private Long episodeId;

    private Integer exportStatus;

    private Integer exportProgress;

    @MediaUrl
    private String finalVideoUrl;

    @MediaUrl
    private String coverUrl;

    private String errorMsg;

    private String exportTaskId;

    @MediaUrl
    private String pendingVideoUrl;

    private Boolean needReaudit;
}
