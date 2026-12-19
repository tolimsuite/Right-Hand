package cn.tolim.righthand.application.core.compose.domain;

import java.util.List;
import lombok.Data;

@Data
public class ComposeCommand {

    private String globalBgmUrl;

    private List<ComposeGroup> groups;

    private String alignStrategy;

    private String resolution;

    private String aspectRatio;

    private Boolean sourceAudioEnabled;

    private Long userId;

    private String callbackCategory;

    private Long callbackRecordId;

    private Long projectId;

    private Long episodeId;

    private String composeBatchId;

    private Long parentTaskId;

    private String parentExecutionTraceId;
}
