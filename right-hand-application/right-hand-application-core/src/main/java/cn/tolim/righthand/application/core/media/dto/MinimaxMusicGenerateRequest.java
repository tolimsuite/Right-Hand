package cn.tolim.righthand.application.core.media.dto;

import lombok.Data;

@Data
public class MinimaxMusicGenerateRequest {
    private String modelCode;
    private String capabilityCode;
    private String prompt;
    private String lyrics;
    private Boolean instrumental;
    private Boolean lyricsOptimizer;
    private String audioFormat;
    private Integer sampleRate;
    private Integer bitrate;
    private Boolean aigcWatermark;
    private Long referenceAudioId;
    private String coverFeatureId;
}
