package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.request.dto.MediaTaskRequest;
import cn.tolim.righthand.request.dto.TaskAcceptedView;
import cn.tolim.righthand.task.media.MediaTaskSubmission;
import cn.tolim.righthand.task.media.MediaTaskSubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.MEDIA_TASKS)
public class MediaTaskController {

    private final MediaTaskSubmissionService submissionService;

    public MediaTaskController(MediaTaskSubmissionService submissionService) {
        this.submissionService = Validate.notNull(submissionService, "submissionService");
    }

    @Operation(summary = "提交媒体生成任务")
    @PostMapping
    public ResponseEntity<TaskAcceptedView> create(@Valid @RequestBody MediaTaskRequest request) {
        Task task = submissionService.submit(new MediaTaskSubmission(Id.of(request.canvasId()), request.capability(),
                request.prompt(), request.modelId(), request.options(), Boolean.TRUE.equals(request.async())));
        return ResponseEntity.accepted()
                .location(URI.create(ApiRoutes.MEDIA_TASKS + "/" + task.taskId().value()))
                .body(new TaskAcceptedView(task.taskId().value(), task.status().code()));
    }
}
