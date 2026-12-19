package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class TaskResumeRequest {
    @NotNull(message = "任务ID不能为空")
    @Positive(message = "任务ID无效")
    private Long taskId;
}
