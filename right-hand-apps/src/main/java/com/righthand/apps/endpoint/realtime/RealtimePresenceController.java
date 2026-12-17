package com.righthand.apps.endpoint.realtime;

import com.righthand.canvas.service.CanvasService;
import com.righthand.generation.service.task.ImageGenerationService;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.realtime.service.hub.RealtimeChannels;
import com.righthand.realtime.service.presence.RealtimePresenceConnection;
import com.righthand.realtime.service.presence.RealtimePresenceService;
import com.righthand.support.ApiPaths;
import java.time.Instant;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class RealtimePresenceController {
    private final RealtimePresenceService presenceService;
    private final CanvasService canvasService;
    private final ImageGenerationService generationService;
    private final IdentityService identityService;

    public RealtimePresenceController(
            RealtimePresenceService presenceService,
            CanvasService canvasService,
            ImageGenerationService generationService,
            IdentityService identityService) {
        this.presenceService = presenceService;
        this.canvasService = canvasService;
        this.generationService = generationService;
        this.identityService = identityService;
    }

    @GetMapping("/workspaces/{workspaceId}/presence")
    @PreAuthorize("hasAuthority('canvas:read')")
    public ResponseEntity<RealtimePresenceResponse> workspacePresence(@PathVariable long workspaceId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        canvasService.changes(workspaceId, 0, 1, actor);
        return presenceResponse(RealtimeChannels.workspace(workspaceId));
    }

    @GetMapping("/image-generations/{taskId}/presence")
    @PreAuthorize("hasAuthority('generation:read')")
    public ResponseEntity<RealtimePresenceResponse> imageGenerationPresence(@PathVariable long taskId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        generationService.getTask(taskId, actor);
        return presenceResponse(RealtimeChannels.imageGeneration(taskId));
    }

    private ResponseEntity<RealtimePresenceResponse> presenceResponse(String channel) {
        List<RealtimePresenceConnection> connections = presenceService.activeConnections(channel);
        RealtimePresenceResponse response = new RealtimePresenceResponse(
                channel,
                connections.size(),
                connections.stream().map(RealtimePresenceConnectionResponse::from).toList());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    public record RealtimePresenceResponse(
            String channel, int connectionCount, List<RealtimePresenceConnectionResponse> connections) {
        public RealtimePresenceResponse {
            connections = List.copyOf(connections);
        }
    }

    public record RealtimePresenceConnectionResponse(
            String connectionId,
            String instanceId,
            Instant connectedAt,
            Instant lastHeartbeatAt,
            Instant expiresAt) {
        private static RealtimePresenceConnectionResponse from(RealtimePresenceConnection connection) {
            return new RealtimePresenceConnectionResponse(
                    connection.connectionId(),
                    connection.instanceId(),
                    connection.connectedAt(),
                    connection.lastHeartbeatAt(),
                    connection.expiresAt());
        }
    }
}
