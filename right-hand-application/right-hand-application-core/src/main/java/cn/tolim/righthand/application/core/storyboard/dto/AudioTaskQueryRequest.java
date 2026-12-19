package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AudioTaskQueryRequest {

    @NotNull(message = "任务ID不能为空")
    private Long taskId;
}
