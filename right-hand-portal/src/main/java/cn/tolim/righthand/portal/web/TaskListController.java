package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.request.dto.TaskPageView;
import cn.tolim.righthand.request.dto.TaskView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.TASKS)
public class TaskListController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final TaskRepository taskRepository;

    public TaskListController(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    @Operation(summary = "分页查询任务列表")
    @GetMapping
    public TaskPageView list(@RequestParam(name = "canvasId", required = false) String canvasId,
                             @RequestParam(name = "status", required = false) List<String> statuses,
                             @RequestParam(name = "providerId", required = false) String providerId,
                             @RequestParam(name = "modelId", required = false) String modelId,
                             @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                             @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        TaskSearchCriteria criteria = new TaskSearchCriteria(Id.of(canvasId), statusesOf(statuses), providerId,
                modelId);
        PageResponse<Task> found = taskRepository.search(criteria,
                PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                        parseNumber(size, "size", Integer::parseInt)));
        return new TaskPageView(found.items().stream().map(TaskListController::toView).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    private static Set<TaskStatus> statusesOf(List<String> statuses) {
        if (statuses == null) {
            return Set.of();
        }
        return statuses.stream().map(TaskStatus::fromCode).collect(Collectors.toUnmodifiableSet());
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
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
