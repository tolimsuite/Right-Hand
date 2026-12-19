package cn.tolim.righthand.application.core.step.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StepStatusRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private Long episodeId;
}
