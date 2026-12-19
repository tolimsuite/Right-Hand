package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TaskDetailRequest {

    @NotNull(message = "任务ID不能为空")
    private Long taskId;
}
