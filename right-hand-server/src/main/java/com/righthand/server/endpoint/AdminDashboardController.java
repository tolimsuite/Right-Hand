package com.righthand.server.endpoint;

import com.righthand.admin.service.AdminDashboardService;
import com.righthand.server.api.ApiPaths;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin")
public class AdminDashboardController {
    private final AdminDashboardService dashboardService;

    public AdminDashboardController(AdminDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('admin:manage')")
    public DashboardResponse dashboard() {
        AdminDashboardService.DashboardView view = dashboardService.overview();
        return new DashboardResponse(
                view.users(), view.projects(), view.workspaces(), view.assets(), view.imageGenerationTasks(),
                view.assistantSessions(), view.studioWorks(), view.skills(), view.notifications(),
                view.generatedAt());
    }

    @GetMapping("/ops/health")
    @PreAuthorize("hasAuthority('admin:manage')")
    public OpsHealthResponse health() {
        AdminDashboardService.OpsHealthView view = dashboardService.health();
        return new OpsHealthResponse(
                view.healthy(), view.databaseProduct(), view.databaseVersion(), view.serverTime(),
                view.uptimeMillis(), view.javaVersion(), view.availableProcessors(),
                view.usedMemoryBytes(), view.totalMemoryBytes(), view.maxMemoryBytes());
    }

    public record DashboardResponse(
            long users, long projects, long workspaces, long assets, long imageGenerationTasks,
            long assistantSessions, long studioWorks, long skills, long notifications, Instant generatedAt) {
    }

    public record OpsHealthResponse(
            boolean healthy, String databaseProduct, String databaseVersion, Instant serverTime,
            long uptimeMillis, String javaVersion, int availableProcessors,
            long usedMemoryBytes, long totalMemoryBytes, long maxMemoryBytes) {
    }
}
