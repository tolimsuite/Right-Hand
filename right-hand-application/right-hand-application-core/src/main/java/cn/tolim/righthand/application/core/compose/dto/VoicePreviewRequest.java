package cn.tolim.righthand.application.core.compose.dto;

import lombok.Data;

@Data
public class VoicePreviewRequest {

    private String text;

    private Long voiceModelId;

    private String timbreCode;

    private String emotion;

    private Integer emotionScale;
}
