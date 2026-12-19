package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class StoryboardVideoPromptManualRequest {
    @NotNull(message = "分镜ID不能为空")
    private Long storyboardId;

    @NotNull(message = "提示词不能为空")
    @Size(min = 1, max = 20_000, message = "提示词不规范")
    private String videoPrompt;
}
