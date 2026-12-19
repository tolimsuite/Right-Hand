package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class CancelBatchRequest {
    @NotEmpty(message = "任务列表不能为空")
    private List<Long> taskIds;

    private String taskSource;
}
