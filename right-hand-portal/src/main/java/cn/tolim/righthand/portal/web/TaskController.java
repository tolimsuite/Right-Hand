package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.request.dto.CreateTaskRequest;
import cn.tolim.righthand.request.dto.TaskAcceptedView;
import cn.tolim.righthand.request.dto.TaskView;
import cn.tolim.righthand.task.submission.TaskCancellationService;
import cn.tolim.righthand.task.submission.TaskSubmission;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.TASKS)
public class TaskController {

    private final TaskRepository taskRepository;
    private final TaskSubmissionService submissionService;
    private final TaskCancellationService cancellationService;

    public TaskController(TaskRepository taskRepository, TaskSubmissionService submissionService,
                          TaskCancellationService cancellationService) {
        this.taskRepository = taskRepository;
        this.submissionService = submissionService;
        this.cancellationService = cancellationService;
    }

    @Operation(summary = "提交任务")
    @PostMapping
    public ResponseEntity<TaskAcceptedView> create(@Valid @RequestBody CreateTaskRequest request) {
        Task task = submissionService.submit(new TaskSubmission(Id.of(request.canvasId()), request.canvasVersion(),
                request.prompt(), request.providerId(), request.modelId(), request.options()));
        return ResponseEntity.created(URI.create(ApiRoutes.TASKS + "/" + task.taskId().value()))
                .body(new TaskAcceptedView(task.taskId().value(), task.status().code()));
    }

    @Operation(summary = "查询任务详情")
    @GetMapping("/{taskId}")
    public TaskView find(@PathVariable("taskId") String taskId) {
        return taskRepository.findById(Id.of(taskId))
                .map(TaskController::toView)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, taskId));
    }

    @Operation(summary = "取消任务（幂等）")
    @PostMapping("/{taskId}/cancel")
    public TaskView cancel(@PathVariable("taskId") String taskId,
                           @RequestParam(name = "forfeit", defaultValue = "false") boolean forfeit) {
        return toView(cancellationService.cancel(Id.of(taskId), forfeit));
    }

    private static TaskView toView(Task task) {
        TaskFailure failure = task.failure();
        return new TaskView(task.taskId().value(), task.canvasId().value(), task.status().code(),
                task.providerId(), task.modelId(),
                failure == null ? null : failure.code(),
                failure == null ? null : failure.message(),
                task.attemptCount(), task.createdAt().toString());
    }
}
