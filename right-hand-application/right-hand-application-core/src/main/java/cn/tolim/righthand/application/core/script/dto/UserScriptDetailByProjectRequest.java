package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserScriptDetailByProjectRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotNull(message = "集数ID不能为空")
    private Long episodeId;
}
