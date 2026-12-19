package cn.tolim.righthand.application.core.compose.domain;

import lombok.Data;

@Data
public class ComposeTrackItem {

    private ComposeTrackItemType type;

    private String fileId;

    private Double start;

    private Double duration;

    private String subtitleText;

    private Double volume;

    private boolean fade;

    private Double trackDurationSeconds;

    private Double sourceStartSeconds;

    private Double sourceEndSeconds;
}
