package cn.tolim.righthand.application.core.compose.dto.timeline;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TimelineVideoItem {

    private Long genRecordId;

    private String url;

    private Double durationSeconds;

    private Integer volume;

    private Boolean muted;
}
