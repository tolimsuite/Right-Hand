package cn.tolim.righthand.application.core.compose.dto;

import java.util.List;
import lombok.Data;

@Data
public class EpisodeExportRequest {

    private Long episodeEditorId;

    private Long projectId;

    private Long episodeId;

    private String globalBgmUrl;

    private List<ComposeGroupDto> groups;

    private String resolution;

    private String timelineJson;

    private Boolean forceRecompose;
}
