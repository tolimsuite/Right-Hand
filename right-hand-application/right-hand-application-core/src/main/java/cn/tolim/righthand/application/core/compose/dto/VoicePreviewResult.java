package cn.tolim.righthand.application.core.compose.dto;

import lombok.Data;

@Data
public class VoicePreviewResult {

    private String audioUrl;

    private String audioBase64;

    private Integer durationMs;
}
