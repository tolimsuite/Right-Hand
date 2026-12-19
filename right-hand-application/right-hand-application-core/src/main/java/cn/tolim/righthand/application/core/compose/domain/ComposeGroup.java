package cn.tolim.righthand.application.core.compose.domain;

import java.util.List;
import lombok.Data;

@Data
public class ComposeGroup {

    private List<String> videoUrls;

    private List<Double> videoDurations;

    private List<String> audioUrls;

    private List<Double> audioDurations;

    private String subtitle;

    private List<TimedSubtitleCue> subtitleCues;

    private String bgmUrl;
}
