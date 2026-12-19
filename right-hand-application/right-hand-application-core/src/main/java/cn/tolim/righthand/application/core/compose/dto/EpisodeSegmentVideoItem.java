package cn.tolim.righthand.application.core.compose.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Data;

@Data
public class EpisodeSegmentVideoItem {

    private Long storyboardId;

    private Integer sortOrder;

    private String title;

    private Long genRecordId;

    @MediaUrl
    private String videoUrl;

    private Long videoDurationSeconds;

    private Long audioRecordId;

    @MediaUrl
    private String audioUrl;

    private Integer audioDurationMs;

    @MediaUrl
    private String lipSyncVideoUrl;

    private String subtitle;

    private Boolean hasDubbing;
}
