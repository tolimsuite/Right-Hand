package com.righthand.apps.endpoint.assistant.input;

import com.righthand.assistant.service.input.AssistantInputService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantInputController {
    private final AssistantInputService inputService;
    private final IdentityService identityService;

    public AssistantInputController(
            AssistantInputService inputService, IdentityService identityService) {
        this.inputService = inputService;
        this.identityService = identityService;
    }

    @PostMapping("/sessions/{sessionId}/input-requests")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantInputService.InputRequestView create(
            @PathVariable long sessionId, @Valid @RequestBody CreateInputRequest request) {
        return inputService.create(
                sessionId,
                request.prompt(),
                request.runId(),
                identityService.currentPrincipal());
    }

    @GetMapping("/input-requests/{inputId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantInputService.InputRequestView get(@PathVariable long inputId) {
        return inputService.get(inputId, identityService.currentPrincipal());
    }

    @GetMapping("/sessions/{sessionId}/input-requests")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantInputService.InputRequestView> listBySession(
            @PathVariable long sessionId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                inputService.listBySession(
                        sessionId, status, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @PutMapping("/input-requests/{inputId}/draft")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantInputService.InputRequestView saveDraft(
            @PathVariable long inputId, @Valid @RequestBody DraftRequest request) {
        return inputService.saveDraft(
                inputId, request.draft(), identityService.currentPrincipal());
    }

    @PutMapping("/input-requests/{inputId}/view")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantInputService.InputRequestView saveView(
            @PathVariable long inputId, @Valid @RequestBody ViewRequest request) {
        return inputService.saveView(
                inputId, request.view(), identityService.currentPrincipal());
    }

    @PostMapping("/input-requests/{inputId}/submit")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantInputService.InputRequestView submit(
            @PathVariable long inputId, @Valid @RequestBody SubmitRequest request) {
        return inputService.submit(
                inputId, request.input(), identityService.currentPrincipal());
    }

    @PostMapping("/input-requests/{inputId}/suspend")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantInputService.InputRequestView suspend(
            @PathVariable long inputId, @Valid @RequestBody SuspendRequest request) {
        return inputService.suspend(
                inputId, request.reason(), identityService.currentPrincipal());
    }

    public record CreateInputRequest(
            @NotBlank @Size(max = 2000) String prompt, @Positive Long runId) {
    }

    public record DraftRequest(@NotNull JsonNode draft) {
    }

    public record ViewRequest(@NotNull JsonNode view) {
    }

    public record SubmitRequest(@NotNull JsonNode input) {
    }

    public record SuspendRequest(@Size(max = 500) String reason) {
    }
}
