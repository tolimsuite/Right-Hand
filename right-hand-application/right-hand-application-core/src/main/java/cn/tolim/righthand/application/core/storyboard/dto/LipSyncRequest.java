package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class LipSyncRequest {

    @NotNull(message = "分镜ID不能为空")
    private Long storyboardId;

    @Min(value = 1, message = "录音ID无效")
    private Long referenceAudioId;

    private Long voiceLibraryId;

    private Long voiceModelId;

    private String timbreCode;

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
}
