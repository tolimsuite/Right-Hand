package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class TaskResumeRequest {
    @NotNull(message = "{validation.application_core.rps.dto.cancel_task_request.1}")
    @Positive(message = "{validation.application_core.rps.dto.task_resume_request.1}")
    private Long taskId;
}
