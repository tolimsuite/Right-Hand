package cn.tolim.righthand.application.core.compose.dto;

import lombok.Data;

@Data
public class EpisodeFinalVideoDownloadRequest {

    private Long episodeEditorId;

    private Long projectId;

    private Long episodeId;
}
