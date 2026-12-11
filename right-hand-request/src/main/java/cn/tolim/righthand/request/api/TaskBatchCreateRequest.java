package cn.tolim.righthand.request.api;

import cn.tolim.righthand.task.TaskSubmissionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TaskBatchCreateRequest(
        @NotNull @Size(min = 1, max = TaskSubmissionService.MAX_BATCH_SIZE)
        List<@NotNull @Valid CreateTaskRequest> tasks) {
}
