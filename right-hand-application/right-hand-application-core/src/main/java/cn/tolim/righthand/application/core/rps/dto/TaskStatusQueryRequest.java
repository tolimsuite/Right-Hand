package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TaskStatusQueryRequest {
    @NotNull(message = "{validation.application_core.rps.dto.cancel_task_request.1}")
    private Long taskId;
}
