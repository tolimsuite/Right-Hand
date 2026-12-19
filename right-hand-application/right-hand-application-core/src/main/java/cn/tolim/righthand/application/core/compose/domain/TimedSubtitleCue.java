package cn.tolim.righthand.application.core.compose.domain;

import lombok.Data;

@Data
public class TimedSubtitleCue {

    private Double startSeconds;

    private Double endSeconds;

    private String speaker;

    private String text;

    private String source;
}
