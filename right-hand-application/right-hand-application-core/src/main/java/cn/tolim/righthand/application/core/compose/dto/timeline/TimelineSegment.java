package cn.tolim.righthand.application.core.compose.dto.timeline;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TimelineSegment {

    private Long storyboardId;

    private Integer sortOrder;

    private TimelineVideoItem video;

    private TimelineVoiceItem voice;

    private TimelineSubtitleItem subtitle;
}
