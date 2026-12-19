package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardListRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private Long episodeId;
}
