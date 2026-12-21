package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AudioTaskQueryRequest {

    @NotNull(message = "{validation.application_core.rps.dto.cancel_task_request.1}")
    private Long taskId;
}
