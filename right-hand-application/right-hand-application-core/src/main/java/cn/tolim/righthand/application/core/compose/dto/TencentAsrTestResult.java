package cn.tolim.righthand.application.core.compose.dto;

import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import java.util.List;
import lombok.Data;

@Data
public class TencentAsrTestResult {

    private String fileName;

    private Long fileSize;

    private Double durationSeconds;

    private String text;

    private String rawText;

    private Integer cueCount;

    private List<TimedSubtitleCue> cues;

    private Long elapsedMs;
}
