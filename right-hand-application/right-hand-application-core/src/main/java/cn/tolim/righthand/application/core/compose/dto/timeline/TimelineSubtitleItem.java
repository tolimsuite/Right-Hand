package cn.tolim.righthand.application.core.compose.dto.timeline;

import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import cn.tolim.righthand.application.core.compose.enums.SubtitleRecognitionStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TimelineSubtitleItem {

    private String text;

    private Integer fontSize;

    private String fontColor;

    private String fontFamily;

    private String position;

    private Boolean show;

    private List<TimedSubtitleCue> cues;

    private String sourceMediaFingerprint;

    private String sourceDialogueFingerprint;

    private SubtitleRecognitionStatus recognitionStatus;

    private String recognitionProvider;

    private String recognitionUpdatedAt;

    private String recognitionError;
}
