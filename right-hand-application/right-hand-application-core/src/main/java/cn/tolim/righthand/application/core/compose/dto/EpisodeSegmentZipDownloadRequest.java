package cn.tolim.righthand.application.core.compose.dto;

import lombok.Data;

@Data
public class EpisodeSegmentZipDownloadRequest {

    private Long projectId;

    private Long episodeId;

    private Boolean includeImages;

    private Boolean includeVideos;

    private Boolean includeAudios;

    private Boolean includeSubtitles;
}
