package com.righthand.server.endpoint;

import com.righthand.admin.service.AdminTaskMonitorService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin/tasks")
public class AdminTaskMonitorController {
    private final AdminTaskMonitorService taskMonitorService;

    public AdminTaskMonitorController(AdminTaskMonitorService taskMonitorService) {
        this.taskMonitorService = taskMonitorService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('admin:manage')")
    public TaskSummaryResponse summary() {
        AdminTaskMonitorService.TaskSummary summary = taskMonitorService.summary();
        return new TaskSummaryResponse(summary.imageGenerationTasks(), summary.studioGenerationJobs());
    }

    @GetMapping("/image-generations")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<ImageTaskResponse> listImageTasks(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(taskMonitorService.listImageTasks(status, page, size),
                AdminTaskMonitorController::toImageTask);
    }

    @GetMapping("/studio-generation-jobs")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<StudioTaskResponse> listStudioJobs(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(taskMonitorService.listStudioJobs(status, page, size),
                AdminTaskMonitorController::toStudioTask);
    }

    private static ImageTaskResponse toImageTask(AdminTaskMonitorService.ImageTaskView view) {
        return new ImageTaskResponse(view.id(), view.ownerUserId(), view.status(), view.billingStatus(),
                view.modelCode(), view.errorCode(), view.errorMessage(), view.attemptCount(),
                view.createdAt(), view.updatedAt());
    }

    private static StudioTaskResponse toStudioTask(AdminTaskMonitorService.StudioTaskView view) {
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
