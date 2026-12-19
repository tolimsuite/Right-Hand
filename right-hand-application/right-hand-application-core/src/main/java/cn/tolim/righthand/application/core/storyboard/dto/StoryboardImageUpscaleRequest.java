package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardImageUpscaleRequest {
    @NotNull(message = "记录不存在")
    private Long genRecordId;

    @NotBlank(message = "模型不能空")
    private String modelCode;

    private String resolution;
}
