package com.righthand.apps.endpoint.model.monitor;

import com.righthand.model.service.monitor.ModelRequestLogService;
import com.righthand.model.service.monitor.ModelRequestLogService.RequestLogDetailView;
import com.righthand.model.service.monitor.ModelRequestLogService.RequestLogSettingsView;
import com.righthand.model.service.monitor.ModelRequestLogService.RequestLogSummaryView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/model-request-logs")
public class ModelRequestLogController {
    private final ModelRequestLogService service;

    public ModelRequestLogController(ModelRequestLogService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('model:request-log:read')")
    public PageResponse<RequestLogSummaryView> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Long before,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listLogs(type, provider, model, before, page, size), view -> view);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('model:request-log:manage')")
    public ResponseEntity<RequestLogDetailView> record(@Valid @RequestBody RecordLogRequest request) {
        RequestLogDetailView view = service.recordLog(new ModelRequestLogService.RecordLogCommand(
                request.modelCode(), request.providerCode(), request.modelType(), request.operation(),
                request.taskId(), request.businessId(), request.businessType(), request.startedAt(),
                request.elapsedMs(), request.status(), request.httpStatus(), request.errorCode(),
                request.requestJson(), request.responseJson()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(view.id()).toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/{logId}")
    @PreAuthorize("hasAuthority('model:request-log:read')")
    public RequestLogDetailView detail(@PathVariable long logId) {
        return service.getLog(logId);
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('model:request-log:read')")
    public RequestLogSettingsView settings() {
        return service.getSettings();
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('model:request-log:manage')")
    public RequestLogSettingsView saveSettings(@Valid @RequestBody SettingsRequest request) {
        return service.saveSettings(new RequestLogSettingsView(request.enabled(), request.retentionDays(),
                request.maxBodyChars(), request.captureRequest(), request.captureResponse()));
    }

    public record RecordLogRequest(
            @NotBlank @Size(max = 191) String modelCode,
            @Size(max = 100) String providerCode,
            @NotBlank @Size(max = 32) String modelType,
            @NotBlank @Size(max = 48) String operation,
            Long taskId,
            Long businessId,
            @Size(max = 64) String businessType,
            Instant startedAt,
            @Min(0) Long elapsedMs,
            @NotBlank @Size(max = 32) String status,
            @Min(100) @Max(599) Integer httpStatus,
            @Size(max = 64) String errorCode,
            String requestJson,
            String responseJson) {
    }

    public record SettingsRequest(
            @NotNull Boolean enabled,
            @NotNull @Min(1) @Max(3650) Integer retentionDays,
            @NotNull @Min(0) @Max(1000000) Integer maxBodyChars,
            @NotNull Boolean captureRequest,
            @NotNull Boolean captureResponse) {
    }
}
