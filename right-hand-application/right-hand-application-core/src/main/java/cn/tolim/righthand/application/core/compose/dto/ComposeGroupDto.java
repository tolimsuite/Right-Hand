package cn.tolim.righthand.application.core.compose.dto;

import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import java.util.List;
import lombok.Data;

@Data
public class ComposeGroupDto {

    private Long storyboardId;

    private List<String> videoUrls;

    private List<Double> videoDurations;

    private List<String> audioUrls;

    private List<Double> audioDurations;

    private String subtitle;

    private List<TimedSubtitleCue> subtitleCues;

    private String subtitleSourceMediaFingerprint;

    private String bgmUrl;
}
