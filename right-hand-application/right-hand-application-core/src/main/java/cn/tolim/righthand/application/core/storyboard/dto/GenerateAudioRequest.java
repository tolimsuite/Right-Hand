package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class GenerateAudioRequest {

    @NotNull(message = "分镜ID不能为空")
    private Long storyboardId;

    @NotBlank(message = "配音文字不能为空")
    private String ttsText;

    private Long voiceModelId;

    private String timbreCode;

    private Long voiceLibraryId;

    private String emotion;

    @Min(value = 1, message = "情感强度无效")
    @Max(value = 5, message = "情感强度无效")
    private Integer emotionScale;

    @Min(value = -50, message = "语速无效")
    @Max(value = 100, message = "语速无效")
    private Integer speechRate;

    @Min(value = -50, message = "音量无效")
    @Max(value = 100, message = "音量无效")
    private Integer loudnessRate;

    @Min(value = -12, message = "音调无效")
    @Max(value = 12, message = "音调无效")
    private Integer pitch;

    @Pattern(regexp = "(?i)mp3|wav|pcm|ogg_opus|opus|flac", message = "音频格式无效")
    private String audioFormat;

    @Min(value = 8000, message = "采样率无效")
    @Max(value = 48000, message = "采样率无效")
    private Integer sampleRate;
}
