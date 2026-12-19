package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserScriptQueryRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private Long episodeId;

    private Integer status;
}
