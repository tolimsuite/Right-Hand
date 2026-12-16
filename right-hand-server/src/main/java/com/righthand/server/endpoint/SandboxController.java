package com.righthand.server.endpoint;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.sandbox.service.SandboxExecutionView;
import com.righthand.sandbox.service.SandboxFileContent;
import com.righthand.sandbox.service.SandboxFileWriteResult;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/sandbox")
public class SandboxController {
    private final SandboxService sandboxService;
    private final IdentityService identityService;

    public SandboxController(SandboxService sandboxService, IdentityService identityService) {
        this.sandboxService = sandboxService;
        this.identityService = identityService;
    }

    @PostMapping("/sessions")
    @PreAuthorize("hasAuthority('sandbox:write')")
    public ResponseEntity<SandboxSessionView> createSession(@Valid @RequestBody CreateSessionRequest request) {
        LocalPrincipal actor = identityService.currentPrincipal();
        SandboxSessionView view = sandboxService.createSession(
                actor.id(), request.runtimeRunId(), request.template(), request.timeoutSeconds());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{sessionId}")
                .buildAndExpand(view.id())
                .toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAuthority('sandbox:read')")
    public PageResponse<SandboxSessionView> listSessions(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return PageResponse.from(
                sandboxService.listSessions(actor.id(), actor.isAdmin(), status, page, size),
                view -> view);
    }

    @GetMapping("/sessions/{sessionId}")
    @PreAuthorize("hasAuthority('sandbox:read')")
    public SandboxSessionView getSession(@PathVariable long sessionId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.getSessionForOwner(sessionId, actor.id(), actor.isAdmin());
    }

    @PostMapping("/sessions/{sessionId}/pause")
    @PreAuthorize("hasAuthority('sandbox:write')")
    public SandboxSessionView pauseSession(@PathVariable long sessionId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.pauseSession(sessionId, actor.id(), actor.isAdmin());
    }

    @PostMapping("/sessions/{sessionId}/resume")
    @PreAuthorize("hasAuthority('sandbox:write')")
    public SandboxSessionView resumeSession(@PathVariable long sessionId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.resumeSession(sessionId, actor.id(), actor.isAdmin());
    }

    @PostMapping("/sessions/{sessionId}/timeout")
    @PreAuthorize("hasAuthority('sandbox:write')")
    public SandboxSessionView updateTimeout(
            @PathVariable long sessionId, @Valid @RequestBody TimeoutRequest request) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.updateTimeout(
                sessionId, actor.id(), actor.isAdmin(), request.timeoutSeconds());
    }

    @DeleteMapping("/sessions/{sessionId}")
    @PreAuthorize("hasAuthority('sandbox:write')")
    public ResponseEntity<Void> terminateSession(@PathVariable long sessionId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        sandboxService.terminateSession(sessionId, actor.id(), actor.isAdmin());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions/{sessionId}/execute")
    @PreAuthorize("hasAuthority('sandbox:execute')")
    public SandboxExecutionView executeCode(
            @PathVariable long sessionId, @Valid @RequestBody ExecuteCodeRequest request) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.executeCode(
                sessionId, actor.id(), actor.isAdmin(), request.code(), request.language());
    }

    @PostMapping("/sessions/{sessionId}/commands")
    @PreAuthorize("hasAuthority('sandbox:execute')")
    public SandboxExecutionView executeCommand(
            @PathVariable long sessionId, @Valid @RequestBody ExecuteCommandRequest request) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.executeCommand(sessionId, actor.id(), actor.isAdmin(), request.command());
    }

    @PostMapping("/sessions/{sessionId}/files")
    @PreAuthorize("hasAuthority('sandbox:execute')")
    public SandboxFileWriteResult writeFile(
            @PathVariable long sessionId, @Valid @RequestBody WriteFileRequest request) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.writeFile(
                sessionId, actor.id(), actor.isAdmin(), request.path(), request.content());
    }

    @GetMapping("/sessions/{sessionId}/files")
    @PreAuthorize("hasAuthority('sandbox:execute')")
    public SandboxFileContent readFile(@PathVariable long sessionId, @RequestParam String path) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return sandboxService.readFile(sessionId, actor.id(), actor.isAdmin(), path);
    }

    @GetMapping("/sessions/{sessionId}/executions")
    @PreAuthorize("hasAuthority('sandbox:read')")
    public PageResponse<SandboxExecutionView> listExecutions(
            @PathVariable long sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return PageResponse.from(
                sandboxService.listExecutions(sessionId, actor.id(), actor.isAdmin(), page, size),
                view -> view);
    }

    public record CreateSessionRequest(
            @Size(max = 200) String template,
            @Min(1) Integer timeoutSeconds,
            @Positive Long runtimeRunId) {
    }

    public record TimeoutRequest(@NotNull @Min(1) Integer timeoutSeconds) {
    }

    public record ExecuteCodeRequest(@NotBlank String code, @Size(max = 64) String language) {
    }

    public record ExecuteCommandRequest(@NotBlank String command) {
    }

    public record WriteFileRequest(@NotBlank @Size(max = 1024) String path, @NotNull String content) {
    }
}
