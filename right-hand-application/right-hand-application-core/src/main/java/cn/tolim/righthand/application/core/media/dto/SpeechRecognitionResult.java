package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import java.util.List;
import lombok.Data;

@Data
public class SpeechRecognitionResult {

    private String text;

    private String language;

    private Double durationSeconds;

    private List<TimedSubtitleCue> cues;
}
