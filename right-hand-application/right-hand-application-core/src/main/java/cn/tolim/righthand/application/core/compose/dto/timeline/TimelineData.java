package cn.tolim.righthand.application.core.compose.dto.timeline;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TimelineData {

    private Integer version;

    private String resolution;

    private Double totalDurationSeconds;

    private List<TimelineSegment> segments;

    private TimelineBgm bgm;

    private String extraJson;
}
