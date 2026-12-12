package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.request.dto.CreateTaskRequest;
import cn.tolim.righthand.request.dto.TaskAcceptedView;
import cn.tolim.righthand.request.dto.TaskBatchAcceptedView;
import cn.tolim.righthand.request.dto.TaskBatchCreateRequest;
import cn.tolim.righthand.task.submission.TaskSubmission;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
public class TaskBatchController {

    private final TaskSubmissionService submissionService;

    public TaskBatchController(TaskSubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @Operation(summary = "批量提交任务")
    @PostMapping(ApiRoutes.TASKS_BATCH)
    public ResponseEntity<TaskBatchAcceptedView> createBatch(
            @Valid @RequestBody TaskBatchCreateRequest request) {
        List<Task> created = submissionService.submitBatch(
                request.tasks().stream().map(TaskBatchController::toSubmission).toList());
        List<TaskAcceptedView> accepted = created.stream()
                .map(task -> new TaskAcceptedView(task.taskId().value(), task.status().code()))
                .toList();
        return ResponseEntity.created(URI.create(ApiRoutes.TASKS))
                .body(new TaskBatchAcceptedView(accepted.size(), accepted));
    }

    private static TaskSubmission toSubmission(CreateTaskRequest request) {
        return new TaskSubmission(Id.of(request.canvasId()), request.canvasVersion(), request.prompt(),
                request.providerId(), request.modelId(), request.options());
    }
}
