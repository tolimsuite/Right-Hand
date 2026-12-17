package com.righthand.apps.endpoint.assistant.command;

import com.righthand.assistant.service.command.AssistantCommandService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantCommandController {
    private final AssistantCommandService commandService;
    private final IdentityService identityService;

    public AssistantCommandController(
            AssistantCommandService commandService, IdentityService identityService) {
        this.commandService = commandService;
        this.identityService = identityService;
    }

    @GetMapping("/commands")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantCommandService.CommandView> list(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                commandService.list(
                        sessionId, status, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @PostMapping("/commands")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantCommandService.CommandView create(@Valid @RequestBody CreateCommandRequest request) {
        return commandService.create(
                request.sessionId(),
                request.clientRequestId(),
                request.kind(),
                request.payload(),
                identityService.currentPrincipal());
    }

    @GetMapping("/commands/lookup")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantCommandService.CommandView lookup(
            @RequestParam long sessionId, @RequestParam String clientRequestId) {
        return commandService.lookup(
                sessionId, clientRequestId, identityService.currentPrincipal());
    }

    @GetMapping("/commands/{commandId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantCommandService.CommandView get(@PathVariable long commandId) {
        return commandService.get(commandId, identityService.currentPrincipal());
    }

    public record CreateCommandRequest(
            @Positive Long sessionId,
            @NotBlank @Size(max = 128) String clientRequestId,
            @NotBlank @Size(max = 64) String kind,
            JsonNode payload) {
    }
}
