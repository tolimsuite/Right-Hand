package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.request.api.CreateTaskRequest;
import cn.tolim.righthand.request.api.TaskAcceptedView;
import cn.tolim.righthand.request.api.TaskView;
import cn.tolim.righthand.task.TaskCancellationService;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(ApiRoutes.TASKS)
public class TaskController {

    private final TaskRepository taskRepository;
    private final TaskQueue taskQueue;
    private final TaskCancellationService cancellationService;

    public TaskController(TaskRepository taskRepository, TaskQueue taskQueue,
                          TaskCancellationService cancellationService) {
        this.taskRepository = taskRepository;
        this.taskQueue = taskQueue;
        this.cancellationService = cancellationService;
    }

    @PostMapping
    public ResponseEntity<TaskAcceptedView> create(@Valid @RequestBody CreateTaskRequest request) {
        Id canvasId = Id.of(request.canvasId());
        List<Task> active = taskRepository.findActiveByCanvas(canvasId);
        if (!active.isEmpty()) {
            // Ported from novanova (MIT): one active task per partition, which is the canvas here.
            throw new BizException(CommunalErrorCode.CONFLICT, active.get(0).taskId().value());
        }
        Task task = new Task(Id.generate(), canvasId, request.canvasVersion(), request.prompt(), request.providerId(),
                request.modelId(), request.options() == null ? Map.of() : request.options(), TaskStatus.PENDING,
                null, null, 0, Instant.now());
        taskRepository.save(task);
        taskQueue.enqueue(task.taskId());
        return ResponseEntity.created(URI.create(ApiRoutes.TASKS + "/" + task.taskId().value()))
                .body(new TaskAcceptedView(task.taskId().value(), task.status().code()));
    }

    @GetMapping("/{taskId}")
    public TaskView find(@PathVariable("taskId") String taskId) {
        return taskRepository.findById(Id.of(taskId))
                .map(TaskController::toView)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, taskId));
    }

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
