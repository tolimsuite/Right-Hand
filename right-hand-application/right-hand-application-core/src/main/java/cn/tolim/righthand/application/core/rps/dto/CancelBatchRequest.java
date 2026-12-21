package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class CancelBatchRequest {
    @NotEmpty(message = "{validation.application_core.rps.dto.cancel_batch_request.1}")
    private List<Long> taskIds;

    private String taskSource;
}
