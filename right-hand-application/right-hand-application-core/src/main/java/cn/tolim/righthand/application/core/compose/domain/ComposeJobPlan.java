package cn.tolim.righthand.application.core.compose.domain;

import lombok.Data;

@Data
public class ComposeJobPlan {
    private Long taskId;
    private String resolution;
    private Integer outputWidth;
    private Integer outputHeight;
    private String codec;
    private String outputObjectPath;
    private ComposeTracks tracks;
    private ComposeStorageSnapshot storage;
}
