package com.righthand.apps.endpoint.mgt;

import com.righthand.mgt.service.operations.MgtTaskMonitorService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/mgt/tasks")
public class MgtTaskMonitorController {
    private final MgtTaskMonitorService taskMonitorService;

    public MgtTaskMonitorController(MgtTaskMonitorService taskMonitorService) {
        this.taskMonitorService = taskMonitorService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public TaskSummaryResponse summary() {
        MgtTaskMonitorService.TaskSummary summary = taskMonitorService.summary();
        return new TaskSummaryResponse(summary.imageGenerationTasks(), summary.studioGenerationJobs());
    }

    @GetMapping("/image-generations")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public PageResponse<ImageTaskResponse> listImageTasks(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(taskMonitorService.listImageTasks(status, page, size),
                MgtTaskMonitorController::toImageTask);
    }

    @GetMapping("/studio-generation-jobs")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public PageResponse<StudioTaskResponse> listStudioJobs(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(taskMonitorService.listStudioJobs(status, page, size),
                MgtTaskMonitorController::toStudioTask);
    }

    private static ImageTaskResponse toImageTask(MgtTaskMonitorService.ImageTaskView view) {
        return new ImageTaskResponse(view.id(), view.ownerUserId(), view.status(), view.billingStatus(),
                view.modelCode(), view.errorCode(), view.errorMessage(), view.attemptCount(),
                view.createdAt(), view.updatedAt());
    }

    private static StudioTaskResponse toStudioTask(MgtTaskMonitorService.StudioTaskView view) {
        return new StudioTaskResponse(view.id(), view.episodeId(), view.ownerUserId(), view.stage(),
                view.artifactType(), view.modelCode(), view.status(), view.billingStatus(),
                view.errorCode(), view.createdAt(), view.updatedAt(), view.completedAt());
    }

    public record TaskSummaryResponse(
            Map<String, Long> imageGenerationTasks, Map<String, Long> studioGenerationJobs) {
    }

    public record ImageTaskResponse(
            long id, long ownerUserId, String status, String billingStatus, String modelCode,
            String errorCode, String errorMessage, int attemptCount, Instant createdAt, Instant updatedAt) {
    }

    public record StudioTaskResponse(
            long id, long episodeId, long ownerUserId, String stage, String artifactType, String modelCode,
            String status, String billingStatus, String errorCode, Instant createdAt, Instant updatedAt,
            Instant completedAt) {
    }
}
