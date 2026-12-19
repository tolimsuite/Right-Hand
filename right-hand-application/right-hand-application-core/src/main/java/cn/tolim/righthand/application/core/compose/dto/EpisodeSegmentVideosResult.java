package cn.tolim.righthand.application.core.compose.dto;

import java.util.List;
import lombok.Data;

@Data
public class EpisodeSegmentVideosResult {

    private Long projectId;

    private Long episodeId;

    private Integer totalSegments;

    private Integer videoReadyCount;

    private Integer dubbedCount;

    private List<EpisodeSegmentVideoItem> items;
}
