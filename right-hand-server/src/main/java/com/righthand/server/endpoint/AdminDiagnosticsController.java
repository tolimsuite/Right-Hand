package com.righthand.server.endpoint;

import com.righthand.admin.service.AdminDiagnosticsService;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1)
public class AdminDiagnosticsController {
    private final AdminDiagnosticsService diagnosticsService;
    private final IdentityService identityService;

    public AdminDiagnosticsController(
            AdminDiagnosticsService diagnosticsService, IdentityService identityService) {
        this.diagnosticsService = diagnosticsService;
        this.identityService = identityService;
    }

    @PostMapping("/diagnostics/reports")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminDiagnosticsService.DiagnosticView report(@Valid @RequestBody ReportRequest request) {
        return diagnosticsService.report(
                identityService.currentPrincipal().id(), request.severity(), request.category(),
                request.message(), request.detailsJson());
    }

    @GetMapping("/admin/diagnostics/reports")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<DiagnosticResponse> list(
            @RequestParam(required = false) String severity,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(diagnosticsService.list(severity, page, size),
                view -> new DiagnosticResponse(view.id(), view.userId(), view.severity(), view.category(),
                        view.message(), view.detailsJson(), view.createdAt()));
    }

    @GetMapping("/admin/diagnostics/summary")
    @PreAuthorize("hasAuthority('admin:manage')")
    public Map<String, Long> summary() {
        return diagnosticsService.summary();
    }

    @DeleteMapping("/admin/diagnostics/reports/{eventId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long eventId) {
        diagnosticsService.delete(eventId);
    }

    public record ReportRequest(
            @NotBlank @Size(max = 16) String severity,
            @NotBlank @Size(max = 64) String category,
            @NotBlank @Size(max = 1000) String message,
            @Size(max = 100000) String detailsJson) {
    }

    public record DiagnosticResponse(
            Long id, Long userId, String severity, String category, String message,
            String detailsJson, Instant createdAt) {
    }
}
