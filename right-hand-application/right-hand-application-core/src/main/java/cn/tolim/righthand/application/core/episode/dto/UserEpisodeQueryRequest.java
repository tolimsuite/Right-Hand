package cn.tolim.righthand.application.core.episode.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserEpisodeQueryRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private String comicTitle;

    private Integer status;
}
