package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardGenRecordListRequest {
    @NotNull(message = "项目不存在")
    private Long projectId;

    @NotNull(message = "剧集不能空")
    private Long episodeId;

    private Long storyboardId;

    @NotBlank(message = "类型不能空")
    private String type;
}
