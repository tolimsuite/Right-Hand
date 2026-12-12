package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.request.dto.TaskSummaryView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.TASKS)
public class TaskSummaryController {

    private final TaskRepository taskRepository;

    public TaskSummaryController(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    @Operation(summary = "查询任务汇总统计")
    @GetMapping("/summary")
    public TaskSummaryView summary(@RequestParam(name = "canvasId", required = false) String canvasId) {
        return TaskSummaryView.of(taskRepository.summarize(canvasId == null ? null : Id.of(canvasId)));
    }
}
