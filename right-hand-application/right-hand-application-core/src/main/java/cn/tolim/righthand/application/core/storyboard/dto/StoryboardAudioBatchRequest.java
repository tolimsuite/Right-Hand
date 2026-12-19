package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardAudioBatchRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotNull(message = "剧集ID不能为空")
    private Long episodeId;

    private List<Long> storyboardIds;

    private Long voiceLibraryId;

    private Long voiceModelId;

    private String timbreCode;

    private Boolean overwrite;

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

    private String resolution;
}
