package com.righthand.apps.endpoint.realtime;

import com.righthand.canvas.service.CanvasService;
import com.righthand.generation.service.task.ImageGenerationService;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.realtime.service.hub.RealtimeChannels;
import com.righthand.realtime.service.ticket.RealtimeTicket;
import com.righthand.realtime.service.ticket.RealtimeTicketService;
import com.righthand.support.ApiPaths;
import java.time.Instant;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class RealtimeTicketController {
    private final RealtimeTicketService ticketService;
    private final ImageGenerationService generationService;
    private final CanvasService canvasService;
    private final IdentityService identityService;

    public RealtimeTicketController(
            RealtimeTicketService ticketService,
            ImageGenerationService generationService,
            CanvasService canvasService,
            IdentityService identityService) {
        this.ticketService = ticketService;
        this.generationService = generationService;
        this.canvasService = canvasService;
        this.identityService = identityService;
    }

    @PostMapping("/image-generations/{taskId}/events/ticket")
    @PreAuthorize("hasAuthority('generation:read')")
    public ResponseEntity<RealtimeTicketResponse> imageGenerationTicket(@PathVariable long taskId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        generationService.getTask(taskId, actor);
        RealtimeTicket ticket = ticketService.issue(RealtimeChannels.imageGeneration(taskId));
        return ticketResponse(ticket);
    }

    @PostMapping("/workspaces/{workspaceId}/changes/ticket")
    @PreAuthorize("hasAuthority('canvas:read')")
    public ResponseEntity<RealtimeTicketResponse> workspaceChangesTicket(@PathVariable long workspaceId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        canvasService.changes(workspaceId, 0, 1, actor);
        RealtimeTicket ticket = ticketService.issue(RealtimeChannels.workspace(workspaceId));
        return ticketResponse(ticket);
    }

    private static ResponseEntity<RealtimeTicketResponse> ticketResponse(RealtimeTicket ticket) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(RealtimeTicketResponse.from(ticket));
    }

    public record RealtimeTicketResponse(String ticket, Instant expiresAt, String channel) {
        private static RealtimeTicketResponse from(RealtimeTicket ticket) {
            return new RealtimeTicketResponse(ticket.ticket(), ticket.expiresAt(), ticket.channel());
        }
    }
}
