package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.sync.CanvasSyncStatusService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.request.dto.CanvasSyncStatusView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CANVASES)
public class CanvasSyncStatusController {

    private final CanvasSyncStatusService syncStatusService;

    public CanvasSyncStatusController(CanvasSyncStatusService syncStatusService) {
        this.syncStatusService = syncStatusService;
    }

    @Operation(summary = "查询画布同步状态")
    @GetMapping("/{canvasId}/sync-status")
    public CanvasSyncStatusView status(@PathVariable("canvasId") String canvasId) {
        CanvasSyncStatusService.SyncStatus status = syncStatusService.status(Id.of(canvasId));
        return new CanvasSyncStatusView(status.leases().stream()
                .map(lease -> new CanvasSyncStatusView.LeaseView(lease.nodeId().value(), lease.holder(),
                        lease.expiresAt().toString()))
                .toList(), status.activeTasks());
    }
}
