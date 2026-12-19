package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardCreateRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private Long episodeId;

    private String title;

    private Long sourceStoryboardId;

    @jakarta.validation.constraints.Min(value = 0, message = "insertAfterSort 不能为负")
    private Long insertAfterSort;
}
