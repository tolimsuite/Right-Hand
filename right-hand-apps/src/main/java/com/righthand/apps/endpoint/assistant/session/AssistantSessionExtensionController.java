package com.righthand.apps.endpoint.assistant.session;

import com.righthand.assistant.service.session.AssistantSessionExtensionService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.function.Function;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantSessionExtensionController {
    private final AssistantSessionExtensionService extensionService;
    private final IdentityService identityService;

    public AssistantSessionExtensionController(
            AssistantSessionExtensionService extensionService, IdentityService identityService) {
        this.extensionService = extensionService;
        this.identityService = identityService;
    }

    @GetMapping("/capabilities")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantSessionExtensionService.CapabilitiesView capabilities() {
        return extensionService.capabilities();
    }

    @DeleteMapping("/sessions/{sessionId}")
    @PreAuthorize("hasAuthority('assistant:write')")
    public ResponseEntity<Void> deleteSession(@PathVariable long sessionId) {
        extensionService.deleteSession(sessionId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions/{sessionId}/realtime-ticket")
    @PreAuthorize("hasAuthority('assistant:read')")
    public ResponseEntity<AssistantSessionExtensionService.RealtimeTicketView> realtimeTicket(
            @PathVariable long sessionId) {
        AssistantSessionExtensionService.RealtimeTicketView ticket =
                extensionService.issueRealtimeTicket(sessionId, identityService.currentPrincipal());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ticket);
    }

    @PostMapping("/sessions/{sessionId}/reasoning")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSessionExtensionService.ReasoningView appendReasoning(
            @PathVariable long sessionId, @Valid @RequestBody ReasoningRequest request) {
        return extensionService.appendReasoning(
                sessionId,
                request.kind(),
                request.content(),
                request.runId(),
                identityService.currentPrincipal());
    }

    @GetMapping("/sessions/{sessionId}/reasoning")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantSessionExtensionService.ReasoningView> listReasoning(
            @PathVariable long sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                extensionService.listReasoning(
                        sessionId, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @PostMapping("/sessions/{sessionId}/context/refresh")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSessionExtensionService.ContextRefreshView refreshContext(
            @PathVariable long sessionId) {
        return extensionService.refreshContext(sessionId, identityService.currentPrincipal());
    }

    @GetMapping("/sessions/{sessionId}/events")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantSessionExtensionService.SessionEventView> listEvents(
            @PathVariable long sessionId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                extensionService.listEvents(
                        sessionId, page, size, type, identityService.currentPrincipal()),
                Function.identity());
    }

    @GetMapping("/sessions/{sessionId}/runs/{runId}/steps")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantSessionExtensionService.RunStepView> listRunSteps(
            @PathVariable long sessionId,
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                extensionService.listRunSteps(
                        sessionId, runId, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @PostMapping("/sessions/{sessionId}/runs/{runId}/pause")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSessionExtensionService.RunControlView pauseRun(
            @PathVariable long sessionId, @PathVariable long runId) {
        return extensionService.pauseRun(sessionId, runId, identityService.currentPrincipal());
    }

    @PostMapping("/sessions/{sessionId}/runs/{runId}/resume")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSessionExtensionService.RunControlView resumeRun(
            @PathVariable long sessionId, @PathVariable long runId) {
        return extensionService.resumeRun(sessionId, runId, identityService.currentPrincipal());
    }

    @PostMapping("/sessions/{sessionId}/runs/{runId}/stop")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSessionExtensionService.RunControlView stopRun(
            @PathVariable long sessionId, @PathVariable long runId) {
        return extensionService.stopRun(sessionId, runId, identityService.currentPrincipal());
    }

    public record ReasoningRequest(
            @Size(max = 32) String kind,
            @NotBlank @Size(max = 100000) String content,
            @Positive Long runId) {
    }
}
