package com.righthand.apps.endpoint.model.monitor;

import com.righthand.model.service.monitor.ModelRequestLogService;
import com.righthand.model.service.monitor.ModelRequestLogService.HealthStatView;
import com.righthand.model.service.monitor.ModelRequestLogService.QueueGroup;
import com.righthand.model.service.monitor.ModelRequestLogService.QueueSnapshotView;
import com.righthand.model.service.monitor.ModelRequestLogService.RouteHealthView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/model-monitor")
public class ModelMonitorController {
    private final ModelRequestLogService service;

    public ModelMonitorController(ModelRequestLogService service) {
        this.service = service;
    }

    @GetMapping("/health-stats")
    @PreAuthorize("hasAuthority('model:monitor:read')")
    public PageResponse<HealthStatView> healthStats(
            @RequestParam(required = false) String modelCode,
            @RequestParam(required = false) String providerCode,
            @RequestParam(required = false) Long from,
            @RequestParam(required = false) Long to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listHealthStats(modelCode, providerCode, from, to, page, size), view -> view);
    }

    @PostMapping("/health-stats")
    @PreAuthorize("hasAuthority('model:monitor:write')")
    public HealthStatView ingestHealthStat(@Valid @RequestBody IngestHealthStatRequest request) {
        return service.ingestHealthStat(new ModelRequestLogService.IngestHealthStatCommand(
                request.bucketTime(), request.providerCode(), request.modelCode(), request.mediaType(),
                request.successCount(), request.failCount(), request.totalLatencyMs(),
                request.lastErrorMessage(), request.lastErrorTime()));
    }

    @GetMapping("/snapshot")
    @PreAuthorize("hasAuthority('model:monitor:read')")
    public QueueSnapshotView snapshot() {
        return service.latestQueueSnapshot();
    }

    @PostMapping("/snapshot")
    @PreAuthorize("hasAuthority('model:monitor:write')")
    public QueueSnapshotView saveSnapshot(@Valid @RequestBody SaveQueueSnapshotRequest request) {
        List<ModelRequestLogService.QueueGroup> groups = request.groups().stream()
                .map(group -> new ModelRequestLogService.QueueGroup(group.modelCode(), group.running(), group.queued(), group.capacity()))
                .toList();
        return service.saveQueueSnapshot(new ModelRequestLogService.SaveQueueSnapshotCommand(
                request.totalRunning(), request.totalQueued(), request.totalCapacity(), groups));
    }

    @GetMapping("/route-health")
    @PreAuthorize("hasAuthority('model:monitor:read')")
    public RouteHealthView routeHealth(@RequestParam String modelCode) {
        return service.routeHealth(modelCode);
    }

    public record IngestHealthStatRequest(
            Instant bucketTime,
            @Size(max = 64) String providerCode,
            @NotBlank @Size(max = 128) String modelCode,
            @Size(max = 20) String mediaType,
            @Min(0) Integer successCount,
            @Min(0) Integer failCount,
            @Min(0) Long totalLatencyMs,
            @Size(max = 200) String lastErrorMessage,
            Instant lastErrorTime) {
    }

    public record SaveQueueSnapshotRequest(
            @Min(0) Integer totalRunning,
            @Min(0) Integer totalQueued,
            @Min(0) Integer totalCapacity,
            @NotNull @Size(max = 200) List<@Valid QueueGroup> groups) {
    }

    public record QueueGroup(
            @NotBlank @Size(max = 128) String modelCode,
            @Min(0) int running,
            @Min(0) int queued,
            @Min(0) int capacity) {
    }
}
