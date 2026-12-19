package cn.tolim.righthand.application.core.projectgenconfig.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ProjectGenConfigQueryRequest {
    @NotNull(message = "项目不能空")
    private Long projectId;

    private Long episodeId;
}
