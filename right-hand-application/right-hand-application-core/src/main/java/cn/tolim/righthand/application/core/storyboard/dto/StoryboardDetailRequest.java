package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardDetailRequest {

    @NotNull(message = "分镜ID不能为空")
    private Long id;
}
